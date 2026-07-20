"""
Chaquopy-ready SMART-BP transcription.

Entry point:
    run_yolo(imageFilePath, imageSavePath, device) -> [sbp, dbp, hr]
"""

import contextlib
import json
import os
import sys
import zipfile
from os.path import dirname, join
from pathlib import Path

import cv2
import numpy as np
import torch
import torchvision

try:
    import tflite_runtime.interpreter as _tflite
    _Interpreter = _tflite.Interpreter
except ImportError:
    import importlib
    _Interpreter = importlib.import_module("tensorflow").lite.Interpreter


# Constants

IMG_SIZE     = 640
CONF_THRES   = 0.20
IOU_THRES    = 0.45
MAX_DET      = 300


# Preprocessing (adapted from Ultralytics' YOLO preprocessing pipeline)

def letterbox(im, new_shape=(640, 640), color=(114, 114, 114),
              auto=True, scaleFill=False, scaleup=True, stride=32):
    # Resize image to new_shape while preserving aspect ratio, then pad the
    # shorter side with grey so the output is exactly new_shape. Returns the
    # padded image, the (r, r) scale ratio, and the (dw, dh) half-padding used —
    # callers need ratio/pad to map predicted boxes back to the original image.
    shape = im.shape[:2]
    if isinstance(new_shape, int):
        new_shape = (new_shape, new_shape)

    r = min(new_shape[0] / shape[0], new_shape[1] / shape[1])
    if not scaleup:
        r = min(r, 1.0)

    ratio = r, r
    new_unpad = int(round(shape[1] * r)), int(round(shape[0] * r))
    dw, dh = new_shape[1] - new_unpad[0], new_shape[0] - new_unpad[1]
    if auto:
        # Snap padding to a multiple of stride.
        dw, dh = np.mod(dw, stride), np.mod(dh, stride)
    elif scaleFill:
        dw, dh = 0.0, 0.0
        new_unpad = (new_shape[1], new_shape[0])
        ratio = new_shape[1] / shape[1], new_shape[0] / shape[0]

    dw /= 2
    dh /= 2
    if shape[::-1] != new_unpad:
        im = cv2.resize(im, new_unpad, interpolation=cv2.INTER_LINEAR)
    top, bottom = int(round(dh - 0.1)), int(round(dh + 0.1))
    left, right = int(round(dw - 0.1)), int(round(dw + 0.1))
    im = cv2.copyMakeBorder(im, top, bottom, left, right,
                            cv2.BORDER_CONSTANT, value=color)
    return im, ratio, (dw, dh)


def xywh2xyxy(x):
    # Convert bounding boxes from [cx, cy, w, h] (YOLOv8 native) to
    # [x1, y1, x2, y2] (top-left / bottom-right corners). Works on both
    # NumPy arrays and PyTorch tensors without modifying the original.
    y = x.clone() if isinstance(x, torch.Tensor) else np.copy(x)
    y[:, 0] = x[:, 0] - x[:, 2] / 2
    y[:, 1] = x[:, 1] - x[:, 3] / 2
    y[:, 2] = x[:, 0] + x[:, 2] / 2
    y[:, 3] = x[:, 1] + x[:, 3] / 2
    return y


def clip_coords(boxes, shape):
    # Clamp every bounding-box corner to the image boundary (shape = [H, W])
    # so no coordinate falls outside the visible frame.
    if isinstance(boxes, torch.Tensor):
        boxes[:, 0].clamp_(0, shape[1])
        boxes[:, 1].clamp_(0, shape[0])
        boxes[:, 2].clamp_(0, shape[1])
        boxes[:, 3].clamp_(0, shape[0])
    else:
        boxes[:, [0, 2]] = boxes[:, [0, 2]].clip(0, shape[1])
        boxes[:, [1, 3]] = boxes[:, [1, 3]].clip(0, shape[0])


def scale_coords(img1_shape, coords, img0_shape, ratio_pad=None):
    # Map bounding-box coordinates from the letterboxed model-input space
    # (img1_shape) back to the original image space (img0_shape) by reversing
    # the padding and scale applied in letterbox(). Clips the result to the
    # original image boundary before returning.
    if ratio_pad is None:
        gain = min(img1_shape[0] / img0_shape[0], img1_shape[1] / img0_shape[1])
        pad = ((img1_shape[1] - img0_shape[1] * gain) / 2,
               (img1_shape[0] - img0_shape[0] * gain) / 2)
    else:
        gain = ratio_pad[0][0]
        pad = ratio_pad[1]

    coords[:, [0, 2]] -= pad[0]
    coords[:, [1, 3]] -= pad[1]
    coords[:, :4] /= gain
    clip_coords(coords, img0_shape)
    return coords


def process_image(path):
    # Full preprocessing pipeline for one image:
    #   1. Load via OpenCV (BGR, uint8).
    #   2. Letterbox to IMG_SIZE×IMG_SIZE with no stride-snapping (auto=False).
    #   3. Convert HWC BGR -> CHW RGB, normalise to [0, 1].
    #   4. Add batch dim -> (1, 3, H, W) for PyTorch NMS math.
    #   5. Permute to NHWC for TFLite's expected input layout.
    # Returns: (torch_tensor, original_bgr_image, tflite_input_tensor).
    image = cv2.imread(path)
    if image is None:
        raise FileNotFoundError(f"cv2.imread failed for: {path}")

    resized_img = letterbox(image, (IMG_SIZE, IMG_SIZE),
                            stride=64, auto=False)[0]
    new_im = resized_img.transpose((2, 0, 1))[::-1]  # HWC->CHW, BGR->RGB
    new_im = np.ascontiguousarray(new_im)
    new_im = torch.from_numpy(new_im).float() / 255.0
    new_im = new_im[None]                              # (1, 3, H, W)
    model_input = new_im.permute(0, 2, 3, 1).contiguous()  # NHWC for TFLite
    return new_im, image, model_input


# Inference

_INTERPRETER_CACHE = {}
_NAMES_CACHE = {}


def _load_names(model_path):
    # Ultralytics TFLite exports embed a metadata.json blob (readable as a
    # zip entry) containing the same "names" dict exposed as model.names on
    # a regular Ultralytics YOLO() object.
    with contextlib.suppress(zipfile.BadZipFile, FileNotFoundError, IndexError,
                              json.JSONDecodeError):
        with zipfile.ZipFile(model_path, "r") as archive:
            meta_file = archive.namelist()[0]
            metadata = json.loads(archive.read(meta_file).decode("utf-8"))
            names = metadata.get("names")
            if names:
                return {int(k): v for k, v in names.items()}
    return None


def get_names(model_path):
    # Cached alongside the interpreter so the metadata zip is only parsed
    # once per model_path.
    names = _NAMES_CACHE.get(model_path)
    if names is None:
        names = _load_names(model_path) or {}
        _NAMES_CACHE[model_path] = names
    return names


def get_detections(model_path, model_input):
    # Run TFLite inference on a preprocessed NHWC input tensor. Interpreters
    # are cached by model_path so the .tflite file is only loaded once per
    # process; this avoids repeated disk I/O on the Android device.
    # Returns the raw output tensor (shape varies by model).
    interp = _INTERPRETER_CACHE.get(model_path)
    if interp is None:
        interp = _Interpreter(model_path=model_path)
        interp.allocate_tensors()
        _INTERPRETER_CACHE[model_path] = interp

    input_details = interp.get_input_details()
    output_details = interp.get_output_details()

    arr = model_input.numpy() if isinstance(model_input, torch.Tensor) else model_input
    arr = np.ascontiguousarray(arr.astype(np.float32))

    interp.set_tensor(input_details[0]["index"], arr)
    interp.invoke()
    return interp.get_tensor(output_details[0]["index"])


# YOLOv8-specific NMS (adapted from Ultralytics' transcription pipeline)

def non_max_suppression(prediction, conf_thres=CONF_THRES, iou_thres=IOU_THRES,
                        max_det=MAX_DET):
    # Filter the raw SMART-BP output down to the best non-overlapping detections.
    #
    # For each image in the batch:
    #   1. Discard boxes with implausible width/height.
    #   2. Decode class confidence; drop boxes below conf_thres.
    #   3. If too many candidates remain, keep only the top max_nms by score.
    #   4. Apply torchvision NMS using the class-offset trick (shifting boxes by
    #      class index prevents cross-class suppression).
    #   5. Cap at max_det results.
    #
    # Returns a list of (N, 6) tensors [x1, y1, x2, y2, conf, class_id].
    if not isinstance(prediction, torch.Tensor):
        prediction = torch.tensor(prediction)

    # (B, 4+nc, N) -> (B, N, 4+nc) if the second axis is smaller
    if prediction.ndim == 3 and prediction.shape[1] < prediction.shape[2]:
        prediction = prediction.transpose(1, 2).contiguous()

    nc = prediction.shape[2] - 4
    min_wh, max_wh = 2, 7680
    max_nms = 30000

    output = [torch.zeros((0, 6), device=prediction.device)] * prediction.shape[0]

    for xi, x in enumerate(prediction):
        x = x[((x[:, 2:4] >= min_wh) & (x[:, 2:4] <= max_wh)).all(1)]
        if not x.shape[0]:
            continue

        box = xywh2xyxy(x[:, :4])
        cls_scores = x[:, 4:4 + nc]
        conf, j = cls_scores.max(1, keepdim=True)
        x = torch.cat((box, conf, j.float()), 1)[conf.view(-1) > conf_thres]

        n = x.shape[0]
        if not n:
            continue
        if n > max_nms:
            x = x[x[:, 4].argsort(descending=True)[:max_nms]]

        c = x[:, 5:6] * max_wh                   # class-offset trick: shift boxes by class so NMS doesn't suppress across classes
        boxes, scores = x[:, :4] + c, x[:, 4]
        i = torchvision.ops.nms(boxes, scores, iou_thres)
        if i.shape[0] > max_det:
            i = i[:max_det]
        output[xi] = x[i]

    return output


# Postprocessing (from SMART-BP_Image_Transcription.ipynb)

class Box:
    def __init__(self, coordinate, confidence, classId, names):
        self.coordinate = coordinate
        self.x1 = coordinate[0]
        self.y1 = coordinate[1]
        self.x2 = coordinate[2]
        self.y2 = coordinate[3]
        self.confidence = float(confidence)
        self.classId = classId
        self.names = names

    def className(self):
        return self.names[int(self.classId)]

    def width(self):
        return self.x2 - self.x1

    def height(self):
        return self.y2 - self.y1

    def area(self):
        return self.width() * self.height()

    def isInside(self, otherBox):
        x1I = max(otherBox.x1, self.x1)
        y1I = max(otherBox.y1, self.y1)
        x2I = min(otherBox.x2, self.x2)
        y2I = min(otherBox.y2, self.y2)
        wI = max(0, x2I - x1I)
        hI = max(0, y2I - y1I)
        inter = wI * hI
        if self.area() <= 0:
            return False
        return (inter / self.area() > 0.75)


class BoxCollection:
    def __init__(self):
        self.digits = []
        self.value = 0

    def sortDigit(self):
        n = len(self.digits)
        for i in range(n - 1):
            swapped = False
            for j in range(0, n - i - 1):
                if self.digits[j].x1 > self.digits[j + 1].x1:
                    swapped = True
                    self.digits[j], self.digits[j + 1] = self.digits[j + 1], self.digits[j]
            if not swapped:
                return

    def getValue(self):
        self.sortDigit()
        concat = ''
        for d in self.digits:
            if d.className() != "10":
                concat += d.className()
        if concat != '':
            self.value = int(concat)
        return self.value

    def get10Box(self):
        for d in self.digits:
            if d.className() == "10":
                return d
        return None


class BPValues:
    def __init__(self):
        self.values = []

    def sbp(self):
        try:
            return self.values[0].getValue()
        except IndexError:
            return "-"

    def dbp(self):
        try:
            return self.values[1].getValue()
        except IndexError:
            return "-"

    def hr(self):
        try:
            return self.values[2].getValue()
        except IndexError:
            return "-"

    def identifyValueType(self):
        if len(self.values) == 0:
            return

        def y_center(v):
            b10 = v.get10Box()
            if b10 is not None:
                return (b10.y1 + b10.y2) / 2.0
            ys = [(d.y1 + d.y2) / 2.0 for d in v.digits if d.className() != "10"]
            return float(np.mean(ys)) if ys else float("inf")

        self.values.sort(key=y_center)

    def averageConfidence(self):
        s, n = 0.0, 0
        for v in self.values:
            for d in v.digits:
                s += d.confidence
                n += 1
        return s / n if n else 0.0


def value_y_center(v):
    b10 = v.get10Box()
    if b10 is not None:
        return float((float(b10.y1) + float(b10.y2)) / 2.0)
    ys = [(float(d.y1) + float(d.y2)) / 2.0 for d in v.digits if d.className() != "10"]
    return float(np.mean(ys)) if ys else float("inf")


def digit_count(v):
    return sum(d.className() != "10" for d in v.digits)


def avg_digit_conf(v):
    ds = [d for d in v.digits if d.className() != "10"]
    if not ds:
        return 0.0
    return float(np.mean([float(d.confidence) for d in ds]))


def group_score(v):
    try:
        val = int(v.getValue())
    except Exception:
        val = 0
    return (digit_count(v), avg_digit_conf(v), val)


def keep_best_group_per_row(values, y_tol=35):
    if not values:
        return []

    vals = sorted(values, key=value_y_center)
    rows = []
    for v in vals:
        yc = value_y_center(v)
        placed = False
        for row in rows:
            if abs(yc - row["yc"]) <= y_tol:
                row["items"].append(v)
                row["yc"] = float(np.mean([value_y_center(x) for x in row["items"]]))
                placed = True
                break
        if not placed:
            rows.append({"yc": yc, "items": [v]})

    return [max(r["items"], key=group_score)
            for r in sorted(rows, key=lambda r: r["yc"])]


def _try_fix_group(group, kind):
    digits = [d for d in group.digits if d.className() != "10"]
    if len(digits) < 3:
        return False

    val = group.getValue()
    if kind == "sbp":
        bad = (val < 50) or (val > 240)
    elif kind == "dbp":
        bad = (val < 30) or (val > 180)
    else:
        bad = (val < 25) or (val > 200)

    if not bad:
        return False

    worst = min(digits, key=lambda d: d.confidence)
    group.digits.remove(worst)
    return True


def validate_bp_value(val, kind):
    try:
        val = int(val)
    except Exception:
        return np.nan

    if kind == "sbp" and 50 <= val <= 240:
        return val
    if kind == "dbp" and 30 <= val <= 180:
        return val
    if kind == "hr" and 25 <= val <= 200:
        return val
    return np.nan


# Detections -> BP values

def _detections_to_bp(det_xyxy, det_conf, det_cls, names):
    measurement = BPValues()
    digitBoxes = BoxCollection()
    valueBoxes = BoxCollection()

    for i in range(len(det_xyxy)):
        b = Box(det_xyxy[i], det_conf[i], det_cls[i], names)
        if b.className() == "10":
            valueBoxes.digits.append(b)
        else:
            digitBoxes.digits.append(b)

    for vbox in valueBoxes.digits:
        found = 0
        value = BoxCollection()
        value.digits.append(vbox)
        for dbox in digitBoxes.digits:
            if dbox.isInside(vbox):
                value.digits.append(dbox)
                found += 1
            if found == 3:
                break
        value.sortDigit()
        if sum(d.className() != "10" for d in value.digits) >= 2:
            measurement.values.append(value)

    measurement.values = keep_best_group_per_row(measurement.values, y_tol=35)
    measurement.identifyValueType()

    changed = False
    if len(measurement.values) >= 1:
        changed |= _try_fix_group(measurement.values[0], "sbp")
    if len(measurement.values) >= 2:
        changed |= _try_fix_group(measurement.values[1], "dbp")
    if len(measurement.values) >= 3:
        changed |= _try_fix_group(measurement.values[2], "hr")
    if changed:
        measurement.identifyValueType()

    sbp = validate_bp_value(measurement.sbp(), "sbp")
    dbp = validate_bp_value(measurement.dbp(), "dbp")
    hr = validate_bp_value(measurement.hr(), "hr")
    return sbp, dbp, hr, float(measurement.averageConfidence())


def _default_model_path():
    flat = join(dirname(__file__), "SMART-BP_float16.tflite")
    if os.path.exists(flat):
        return flat


# Match annotation style of Ultralytics' YOLO models

_ANNOT_LW = 30                # bounding-box line width (px)
_ANNOT_FS = _ANNOT_LW / 5.0   # font scale = 6.0
_ANNOT_TF = 10                # text thickness


# Ultralytics' palette (BGR) so each class gets a distinct color

_ULTRALYTICS_HEX = ('FF3838', 'FF9D97', 'FF701F', 'FFB21D', 'CFD231', '48F90A',
                    '92CC17', '3DDB86', '1A9334', '00D4BB', '2C99A8', '00C2FF',
                    '344593', '6473FF', '0018EC', '8438FF', '520085', 'CB38FF',
                    'FF95C8', 'FF37C7')


def _color_for_class(i):
    h = _ULTRALYTICS_HEX[int(i) % len(_ULTRALYTICS_HEX)]
    r = int(h[0:2], 16)
    g = int(h[2:4], 16)
    b = int(h[4:6], 16)
    return (b, g, r)   # OpenCV uses BGR


def _draw_annotations(im0_bgr, det_xyxy, det_conf, det_cls, names):
    """Draw thick boxes + filled-background 'class conf' labels."""
    out = im0_bgr.copy()
    for i in range(len(det_xyxy)):
        x1, y1, x2, y2 = [int(v) for v in det_xyxy[i]]
        cls_id = int(det_cls[i])
        cls_name = names[cls_id] if 0 <= cls_id < len(names) else "?"
        conf = float(det_conf[i])
        label = f"{cls_name} {conf:.2f}"
        color = _color_for_class(cls_id)
        p1 = (x1, y1)
        p2 = (x2, y2)
        # Thick box
        cv2.rectangle(out, p1, p2, color, thickness=_ANNOT_LW, lineType=cv2.LINE_AA)
        # Filled label background
        (tw, th), _bl = cv2.getTextSize(label, cv2.FONT_HERSHEY_SIMPLEX, _ANNOT_FS, _ANNOT_TF)
        outside = p1[1] - th - 3 >= 0
        bp1 = p1
        bp2 = (p1[0] + tw, p1[1] - th - 3 if outside else p1[1] + th + 3)
        cv2.rectangle(out, bp1, bp2, color, -1, cv2.LINE_AA)
        # Label text in white
        ty = p1[1] - 2 if outside else p1[1] + th + 2
        cv2.putText(out, label, (p1[0], ty),
                    cv2.FONT_HERSHEY_SIMPLEX, _ANNOT_FS, (255, 255, 255),
                    thickness=_ANNOT_TF, lineType=cv2.LINE_AA)
    return out


def run_smart_bp(image_path, model_path=None, conf=CONF_THRES, iou=IOU_THRES,
               annotated_save_path=None, names=None):
    try:
        if model_path is None:
            model_path = _default_model_path()

        if names is None:
            names = get_names(model_path)

        im, im0, model_input = process_image(image_path)

        y = get_detections(model_path, model_input)   # (1, 15, 8400)

        # SMART-BP tflite model returns normalized xywh; scale to input-image pixels.
        _, _, h, w = im.shape
        y = torch.tensor(y)
        if y.ndim == 3 and y.shape[1] < y.shape[2]:
            y = y.transpose(1, 2).contiguous()        # -> (1, 8400, 15)
        y[..., :4] = y[..., :4] * torch.tensor([w, h, w, h], dtype=y.dtype)

        det = non_max_suppression(y, conf_thres=conf, iou_thres=iou)[0]
        if det.shape[0] == 0:
            # Still write back the upright image so the review screen has a
            # rotation-correct (un-annotated) JPEG to display.
            if annotated_save_path:
                try:
                    cv2.imwrite(annotated_save_path, im0)
                except Exception as _e:
                    print(f"YOLO_RESULT|warn|imwrite_failed|{_e}")
            return [None, None, None]

        det[:, :4] = scale_coords(im.shape[2:], det[:, :4], im0.shape).round()

        det_np  = det.cpu().numpy()
        xyxy    = det_np[:, :4]
        confs   = det_np[:, 4]
        classes = det_np[:, 5].astype(int)

        if annotated_save_path:
            try:
                annotated = _draw_annotations(im0, xyxy, confs, classes, names)
                cv2.imwrite(str(annotated_save_path), annotated)
            except Exception as _e:
                print(f"YOLO_RESULT|warn|annotate_failed|{_e}")

        sbp, dbp, hr, _ = _detections_to_bp(xyxy, confs, classes, names)

        def _clean(v):
            if v is None or (isinstance(v, float) and np.isnan(v)):
                return None
            return int(v)

        return [_clean(sbp), _clean(dbp), _clean(hr)]

    except Exception as e:
        exc_type, exc_obj, exc_tb = sys.exc_info()
        print(f"SMART-BP_tflite error: {e} at line {exc_tb.tb_lineno if exc_tb else '?'}")
        return [-1, -1, -1]


def run_yolo(imageFilePath, imageSavePath, device):
    result = run_smart_bp(imageFilePath, annotated_save_path=imageSavePath)
    sbp = result[0] if isinstance(result[0], int) else -1
    dbp = result[1] if isinstance(result[1], int) else -1
    hr = result[2] if len(result) > 2 and isinstance(result[2], int) else -1
    print(f"YOLO_RESULT|sbp={sbp}|dbp={dbp}|hr={hr}|device={device}|raw={result}")
    return [sbp, dbp, hr]