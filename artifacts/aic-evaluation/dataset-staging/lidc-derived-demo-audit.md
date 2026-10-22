# LIDC 派生 CT 演示数据登记

该登记只描述本机私有的派生二维 YOLO 切片包。审计过程不解压、不复制原始影像或标签。

## 使用边界

- 仅限内部演示和 CPU 流程联调；不进入学生端。
- `clinicalScorable=false`，临床状态保持 `UNSCORABLE`。
- 该包不包含原始 DICOM 体数据、官方 LUNA 注释或训练成员证明。
- 患者号只用于本地计算分区重叠，登记文件不保存患者号、文件名或标签行。

## 包校验

- 文件：`肺部CT数据集LIDC-IDRI.zip`；大小：971428728 bytes
- SHA-256：`df825ef64ced5977c7bf02e8d247fe70c503f374bb97f6d2932898dba9749fbd`
- ZIP 成员：40418；不安全成员：0；重复成员：0

## 分区统计

| 分区 | 图像 | 标签 | 图像标签配对 | 患者数 | 缺标签 | 孤立标签 |
|---|---:|---:|---:|---:|---:|---:|
| train | 16229 | 16229 | 16229 | 868 | 0 | 0 |
| valid | 2648 | 2648 | 2648 | 710 | 0 | 0 |
| test | 1327 | 1327 | 1327 | 582 | 0 | 0 |

## 患者分区重叠

- `train__valid`：703 个患者号重叠
- `train__test`：575 个患者号重叠
- `valid__test`：503 个患者号重叠

这意味着该派生包不能作为患者级独立测试集，也不能用于证明训练/测试无重叠。

## 类别统计

| 类别 | 标注框数量 |
|---|---:|
| Benign | 5026 |
| Equivocal | 7803 |
| Malignant | 7409 |

生成状态：`clinicalScorable=false`，`clinicalStatus=UNSCORABLE`。报告 JSON：`lidc-derived-demo-audit.json`。
