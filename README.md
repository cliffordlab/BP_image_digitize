# BP Image Digitize

[![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.20654470.svg)](https://doi.org/10.5281/zenodo.20654470)

This repository accompanies the paper:

"An Open Large-Scale, Real-World Dataset of Blood Pressure Device Images and a Benchmark Algorithm for Edge Transcription"

The repository contains:

- A benchmark YOLOv8s-based blood pressure transcription model.
- Code for blood pressure image transcription using both YOLOv8s and Gemini.
- Synthetic blood pressure image generation tools with automatic YOLO-format annotation generation.
- Fine-tuned YOLOv8s model weights used in the benchmark experiments.

## Repository Structure

```text
BP_image_digitize/
│
├── YOLOv8s_Saved_model/
│   └── Fine-tuned benchmark YOLOv8s model weights
│
├── Codes/
│   ├── Image_Transcription/
│   │   ├── YOLOv8s benchmark transcription pipeline
│   │   └── Gemini-based transcription pipeline
│   │
│   └── Synthetic_Image_Transcription/
│       ├── Synthetic BP image generation
│       ├── Automatic YOLO annotation generation
│       └── Helper functions and utilities
│
├── LICENSE
└── README.md
```

## Citation

If you use this repository, dataset, model weights, or code in your research, please cite:

Nikookar et al., An Open Large-Scale, Real-World Dataset of Blood Pressure Device Images and a Benchmark Algorithm for Edge Transcription, 2026.

Software DOI: https://doi.org/10.5281/zenodo.20654470

## License

This repository is released under the GNU Affero General Public License v3.0 (AGPL-3.0).

See the LICENSE file for details.

## Commercial Licensing

This repository contains software and model weights derived from or trained using the Ultralytics YOLOv8 framework.

Commercial users should be aware that use of this repository may require licenses from both:

1. Ultralytics (YOLOv8)
2. The authors of this repository

Ultralytics licensing information is available at: https://www.ultralytics.com/license

For commercial licensing of this repository, dataset, model weights, or related intellectual property, please contact: gari@gatech.edu

## Contact

Questions, bug reports, collaboration inquiries, and licensing requests should be directed to: gari@gatech.edu
