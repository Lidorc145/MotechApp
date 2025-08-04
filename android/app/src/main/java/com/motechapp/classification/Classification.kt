package com.motechapp.classification

import com.motechapp.classification.KNNClassifier
import com.motechapp.Pose

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.vision.holisticlandmarker.HolisticLandmarkerResult
import kotlin.math.acos
import kotlin.math.sqrt
import com.google.mediapipe.tasks.components.containers.Landmark

class Classification(private val context: Context) {

    private val TAG = "ClassificationModule"
    // רשימה שתאגור את כל נתוני ה-Landmarks שהוקלטו
    private val recordedFrames = mutableListOf<HolisticLandmarkerResult>()

    val classifier = KNNClassifier(k = 9)

    init {
        classifier.loadTrainingDataFromFile(context, "pose_samples.csv")
        Log.d(TAG, "Classification module initialized.")
    }

    /**
     * מתחיל הקלטה חדשה.
     * מנקה את רשימת הפריימים הקודמת כדי להתחיל איסוף נתונים נקי.
     */
    fun startRecording() {
        recordedFrames.clear()
        Log.d(TAG, "Recording started. Frame list cleared.")
    }

    /**
     * מוסיף פריים (תוצאת landmarks) לרשימת ההקלטה.
     * @param result התוצאה שהתקבלה ממודל ה-HolisticLandmarker.
     */
    fun addFrameToRecording(result: HolisticLandmarkerResult) {
        recordedFrames.add(result)


            //Log.e("sss", "${result.poseWorldLandmarks()?.size}")
            if(result.poseWorldLandmarks()?.size!=0){
                val prediction = classifier.predict(getFeatureData(result))
                println("הסיווג החזוי הוא: $prediction")
//                Log.e("featureData: ", getFeatureData(result).contentToString())
            }

            //Log.d("PoseLandmarks","${result.poseWorldLandmarks()}")



        // The 'let' block will only execute if poseWorldLandmarks() is not null
        /*
        result.poseWorldLandmarks()?.let { landmarks ->
            // landmarksList is a List<List<Landmark>>. We usually want the first person.
            Log.d("PoseLandmarks","")
            landmarks.forEachIndexed { index, landmark ->
                // Print each landmark with its index and coordinates
                Log.d("","(${landmark.x()}, ${landmark.y()}, ${landmark.z()})")
            }

        }

        result.rightHandWorldLandmarks()?.let { landmarks ->
            // landmarksList is a List<List<Landmark>>. We usually want the first person.
            Log.d("rightHandWorldLandmarks","")
            landmarks.forEachIndexed { index, landmark ->
                // Print each landmark with its index and coordinates
                Log.d("","(${landmark.x()}, ${landmark.y()}, ${landmark.z()})")
            }

        }

        Log.d(TAG, "Frame added. Total frames: ${recordedFrames.size}")
        */
    }

    /**
     * עוצר את ההקלטה ומחזיר את מספר הפריימים שנאספו.
     * בעתיד, כאן אפשר להפעיל את מודל הסיווג על רצף הפריימים.
     * @return מספר הפריימים הכולל שהוקלטו.
     */
    fun stopRecording(): Int {
        Log.d(TAG, "Recording stopped. Collected ${recordedFrames.size} frames.")
        // כאן יבוצע ניתוח של הרצף
        // processSequence(recordedFrames)
        return recordedFrames.size
    }

    fun getFeatureData(result: HolisticLandmarkerResult ):DoubleArray{
        val pose = Pose.fromLandmarkList(result.poseWorldLandmarks())
        val leftElbow=getAngleAndNormal(pose.LEFT_SHOULDER, pose.LEFT_ELBOW, pose.LEFT_WRIST)
        val rightElbow=getAngleAndNormal(pose.RIGHT_SHOULDER, pose.RIGHT_ELBOW, pose.RIGHT_WRIST)
        val leftShoulder=getAngleAndNormal(pose.LEFT_HIP, pose.LEFT_SHOULDER, pose.LEFT_ELBOW)
        val rightShoulder=getAngleAndNormal(pose.RIGHT_HIP, pose.RIGHT_SHOULDER, pose.RIGHT_ELBOW)
        val leftKnee=getAngleAndNormal(pose.LEFT_HIP, pose.LEFT_KNEE, pose.LEFT_ANKLE)
        val rightKnee=getAngleAndNormal(pose.RIGHT_HIP, pose.RIGHT_KNEE, pose.RIGHT_ANKLE)
        val leftHip=getAngleAndNormal(pose.LEFT_SHOULDER, pose.LEFT_HIP, pose.LEFT_KNEE)
        val rightHip=getAngleAndNormal(pose.RIGHT_SHOULDER, pose.RIGHT_HIP, pose.RIGHT_KNEE)

        val featureData = leftElbow+rightElbow+leftShoulder+rightShoulder+leftKnee+rightKnee+leftHip+rightHip
        return featureData
    }


    fun getAngleAndNormal(p1: Landmark, p2: Landmark, p3: Landmark): DoubleArray {
        // --- 1. יצירת וקטורים ---
        // וקטור a: מ-p2 ל-p1
        val a = doubleArrayOf(
            (p1.x() - p2.x()).toDouble(),
            (p1.y() - p2.y()).toDouble(),
            (p1.z() - p2.z()).toDouble()
        )
        // וקטור b: מ-p2 ל-p3
        val b = doubleArrayOf(
            (p3.x() - p2.x()).toDouble(),
            (p3.y() - p2.y()).toDouble(),
            (p3.z() - p2.z()).toDouble()
        )

        // --- 2. חישוב הזווית (באמצעות מכפלה סקלרית) ---
        val dotProduct = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        val magnitudeA = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
        val magnitudeB = sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2])

        var angle = 0.0
        if (magnitudeA > 0 && magnitudeB > 0) {
            var cosineAngle = dotProduct / (magnitudeA * magnitudeB)
            // תיקון קטן לחוסר דיוק
            cosineAngle = cosineAngle.coerceIn(-1.0, 1.0)
            angle = Math.toDegrees(acos(cosineAngle))
        }

        // --- 3. חישוב וקטור הנורמל (באמצעות מכפלה וקטורית) ---
        // N = a x b
        val normal = doubleArrayOf(
            a[1] * b[2] - a[2] * b[1], // Nx
            a[2] * b[0] - a[0] * b[2], // Ny
            a[0] * b[1] - a[1] * b[0]  // Nz
        )

        // --- 4. נירמול וקטור הנורמל ---
        val magnitudeNormal = sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2])
        if (magnitudeNormal > 0) {
            normal[0] /= magnitudeNormal
            normal[1] /= magnitudeNormal
            normal[2] /= magnitudeNormal
        }
        // אם המגניטודה היא 0, הווקטורים מקבילים והנורמל הוא (0,0,0)

        // --- 5. החזרת התוצאות במערך אחד ---
        return doubleArrayOf(angle, normal[0], normal[1], normal[2])
    }

}

