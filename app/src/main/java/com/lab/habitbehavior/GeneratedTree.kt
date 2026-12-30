package com.lab.habitbehavior

// TỆP SINH TỰ ĐỘNG bởi ml/train.py - không sửa tay
object GeneratedTree {
    fun predict(late: Double, social: Double, weekend: Double, streak: Double): Int =
        if (late <= 0.199982) {
            if (social <= 0.500305) {
                if (weekend <= 1.299915) {
                    if (streak <= 2.500000) {
                        0
                    } else {
                        4
                    }
                } else {
                    3
                }
            } else {
                2
            }
        } else {
            1
        }
}
