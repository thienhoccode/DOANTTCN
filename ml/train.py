"""Huấn luyện cây quyết định trên đặc trưng giả lập, xuất ra Kotlin. Chạy: python ml/train.py"""
import numpy as np
from sklearn.tree import DecisionTreeClassifier
from sklearn.model_selection import train_test_split

rng = np.random.default_rng(13)
N = 20000
X = np.c_[rng.uniform(0, .6, N),      # lateRatio: tỷ lệ phút khuya
          rng.uniform(0, 1, N),       # socialRatio: tỷ lệ mạng xã hội + video
          rng.uniform(0, 2.5, N),     # weekendRatio: TB cuối tuần / TB ngày thường
          rng.integers(0, 8, N)]      # overStreak: số ngày vượt liên tiếp
def label(r):                          # quy tắc gán nhãn = du_lieu_mau/cau_goi_y.csv
    if r[0] > .20: return 1
    if r[1] > .50: return 2
    if r[2] > 1.30: return 3
    if r[3] >= 3: return 4
    return 0
y = np.array([label(r) for r in X])
Xtr, Xte, ytr, yte = train_test_split(X, y, test_size=.2, random_state=13, stratify=y)
m = DecisionTreeClassifier(criterion="entropy", max_depth=6, random_state=13).fit(Xtr, ytr)
acc = m.score(Xte, yte)
names = ["late", "social", "weekend", "streak"]
t = m.tree_
def emit(n, d):
    p = "    " * d
    if t.children_left[n] < 0:
        return f"{p}{m.classes_[t.value[n][0].argmax()]}\n"
    return (f"{p}if ({names[t.feature[n]]} <= {t.threshold[n]:.6f}) {{\n{emit(t.children_left[n], d+1)}"
            f"{p}}} else {{\n{emit(t.children_right[n], d+1)}{p}}}\n")
open("app/src/main/java/com/lab/habitbehavior/GeneratedTree.kt", "w").write(
    "package com.lab.habitbehavior\n\n// TỆP SINH TỰ ĐỘNG bởi ml/train.py - không sửa tay\n"
    "object GeneratedTree {\n    fun predict(late: Double, social: Double, weekend: Double, streak: Double): Int =\n"
    + emit(0, 2).rstrip() + "\n}\n")
report = f"train={len(ytr)} test={len(yte)} accuracy={acc:.4f} depth={m.get_depth()} leaves={m.get_n_leaves()}"
open("ml/ket_qua_huan_luyen.txt", "w").write(report + "\n")
print(report)
