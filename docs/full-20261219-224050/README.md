# TomatoScan model evaluation

[Full run on Drive](https://drive.google.com/drive/folders/1lVEUSLVF6LW5k1odLjSeweAZqOZjmeio) · [Recovery notebook](https://colab.research.google.com/drive/1mNfL4ofzjQ2HzNjj3Hv571gsQW-g7Fvq)

## Leaf localization

YOLO11s Float32 used 458 training images and 58 validation images from PlantDoc. The 57 test images contain 134 annotated leaves. The exported model reached 84.44% precision, 75.37% recall, 87.24% mAP50 and 51.89% mAP50–95. These metrics evaluate box localization. A positive detection does not establish plant species.

## Disease classification

EfficientNetV2B0 trained its classification head for 10 epochs. Fine-tuning resumed at epoch 10 after an interruption and stopped at epoch 32. The best checkpoint was epoch 24 (99.70% validation macro F1). On the original 990 test images the Float32 export scored 987/990 (99.70% accuracy, 99.70% macro F1), with 100% top-class agreement against the TensorFlow model.

The original split has 8,906 training, 957 validation and 990 test images. Pixel hashes were disjoint, but augmented images can share a source. Using the first UUID in each filename as the source identifier excluded 123 overlapping test images and two additional copies. The table uses one image per remaining source. Only six mosaic virus examples survive this check. The local notebook now groups related classifier images before splitting future runs.

## Offline evaluation on 865 distinct test sources

| Measurement | Count | Rate |
|---|---:|---:|
| Whole photo classified correctly | 862/865 | 99.65% |
| At least one leaf detected | 822/865 | 95.03% |
| Correct among accepted crops | 818/821 | 99.63% |
| Correct across all photos including missed leaves and abstentions | 818/865 | 94.57% |

The automatic path missed 43 photos, declined one low-confidence crop and returned 3 incorrect labels. This desktop TFLite simulation uses the highest-scoring box at 0.60, 10% padding and a 0.40 disease threshold. It excludes phone quality checks, manual targeting and Gemini. Controlled leaf photos do not establish field performance. Phone resizing may also differ.

| Class | Photos | Whole photo correct | Detected | Accepted | Crop correct |
|---|---:|---:|---:|---:|---:|
| Bacterial spot | 100 | 100 | 100 | 100 | 100 |
| Early blight | 85 | 84 | 83 | 83 | 83 |
| Healthy | 100 | 100 | 98 | 98 | 98 |
| Late blight | 100 | 99 | 86 | 86 | 85 |
| Leaf mold | 74 | 74 | 72 | 72 | 72 |
| Septoria leaf spot | 100 | 100 | 93 | 93 | 93 |
| Two-spotted spider mites | 100 | 100 | 96 | 96 | 95 |
| Target spot | 100 | 100 | 97 | 96 | 96 |
| Tomato mosaic virus | 6 | 6 | 5 | 5 | 5 |
| Tomato yellow leaf curl virus | 100 | 99 | 92 | 92 | 91 |

## Reproduce the paired check

Use Python 3.13 with TensorFlow 2.20, Pillow and NumPy. Run from the project root with the original Drive manifest and archive. Use a fresh output folder to recompute the boxes. [Raw counts and model SHA-256 hashes](paired.json) identify the evaluated exports.

```sh
python scripts/evaluate_leaf_models.py --manifest classification_manifest.csv --archive archive.zip --detector app/src/main/assets/tomatoscan_yolo11s_leaf_float32.tflite --classifier app/src/main/assets/tomatoscan_efficientnetv2b0_float32.tflite --out build/recheck
```
