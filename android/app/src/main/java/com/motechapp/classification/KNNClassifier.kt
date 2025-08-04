package com.motechapp.classification

import kotlin.math.pow
import kotlin.math.sqrt
import android.content.Context
import java.io.BufferedReader
import java.io.IOException

/**
 * מחלקה המממשת את אלגוריתם k-Nearest Neighbors.
 *
 * @param k מספר השכנים הקרובים ביותר שיש לקחת בחשבון.
 */
class KNNClassifier(private val k: Int) {

    // מבנה נתונים פנימי לאחסון נקודה עם התווית שלה
    private data class LabeledPoint(val features: DoubleArray, val label: String)

    // רשימה שתאחסן את כל דגימות האימון
    private val trainingSet = mutableListOf<LabeledPoint>()

    /**
     * "מאמן" את המודל על ידי הוספת דגימות עם תוויות.
     * ב-k-NN, "אימון" הוא פשוט שמירת הנתונים בזיכרון.
     * @param features מערך הפיצ'רים של הדגימה (הזוויות והנורמלים).
     * @param label התווית הנכונה של הדגימה (למשל, "עמידה").
     */
    fun fit(features: DoubleArray, label: String) {
        trainingSet.add(LabeledPoint(features, label))
    }

    /**
     * חוזה את הסיווג של נקודה חדשה על סמך דגימות האימון.
     * @param newFeatures הפיצ'רים של הנקודה החדשה שיש לסווג.
     * @return התווית החזויה (String), או null אם אין נתוני אימון.
     */
    fun predict(newFeatures: DoubleArray): String? {
        if (trainingSet.isEmpty()) {
            return null // לא ניתן לחזות ללא נתוני אימון
        }

        // 1. חשב את המרחק מהנקודה החדשה לכל נקודה בסט האימון
        val distances = trainingSet.map { point ->
            val distance = euclideanDistance(newFeatures, point.features)
            Pair(distance, point.label)
        }

        // 2. מיין את הנקודות לפי מרחק (מהקרוב לרחוק)
        val sortedDistances = distances.sortedBy { it.first }

        // 3. קח את k השכנים הקרובים ביותר
        val kNearestNeighbors = sortedDistances.take(k)

        // 4. בצע "הצבעה" - מצא את התווית הנפוצה ביותר בקרב השכנים
        val votes = kNearestNeighbors.groupBy { it.second } // קבץ לפי תווית
                                    .mapValues { it.value.size } // ספור כמה יש מכל תווית

        // החזר את התווית עם מספר ההצבעות הגבוה ביותר
        return votes.maxByOrNull { it.value }?.key
    }

    /**
     * פונקציית עזר לחישוב מרחק אוקלידי בין שני וקטורים.
     */
    private fun euclideanDistance(a: DoubleArray, b: DoubleArray): Double {
        require(a.size == b.size) { "Vectors must have the same dimension" }

        var sum = 0.0
        for (i in a.indices) {
            sum += (a[i] - b[i]).pow(2)
        }
        return sqrt(sum)
    }

    fun loadTrainingDataFromFile(context: Context, fileName: String) {
        try {
            context.assets.open(fileName).bufferedReader().forEachLine { line ->
                // הפוך את השורה לרשימת מחרוזות לפי הפסיק
                val parts = line.split(',')

                // ודא שהשורה אינה ריקה ומכילה לפחות תווית ופיצ'ר אחד
                if (parts.size > 1) {
                    // *** התיקון כאן ***

                    // התווית היא האיבר הראשון ברשימה
                    val label = parts.first()

                    // הפיצ'רים הם כל האיברים מהאיבר השני ועד הסוף
                    val features = parts.drop(1).map { it.toDouble() }.toDoubleArray()

                    // הוספת הדגימה למודל
                    this.fit(features, label)
                }
            }
        } catch (e: IOException) {
            e.printStackTrace()
            // ניתן להוסיף טיפול בשגיאות יותר מתקדם כאן
        }
    }
}
