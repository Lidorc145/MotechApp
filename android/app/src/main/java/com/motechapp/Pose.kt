package com.motechapp
import com.google.mediapipe.tasks.components.containers.Landmark

data class Pose(
    // פנים
    val NOSE: Landmark, val LEFT_EYE_INNER: Landmark, val LEFT_EYE: Landmark,
    val LEFT_EYE_OUTER: Landmark, val RIGHT_EYE_INNER: Landmark, val RIGHT_EYE: Landmark,
    val RIGHT_EYE_OUTER: Landmark, val LEFT_EAR: Landmark, val RIGHT_EAR: Landmark,
    val MOUTH_LEFT: Landmark, val MOUTH_RIGHT: Landmark,

    // גוף וזרועות
    val LEFT_SHOULDER: Landmark, val RIGHT_SHOULDER: Landmark, val LEFT_ELBOW: Landmark,
    val RIGHT_ELBOW: Landmark, val LEFT_WRIST: Landmark, val RIGHT_WRIST: Landmark,
    val LEFT_PINKY: Landmark, val RIGHT_PINKY: Landmark, val LEFT_INDEX: Landmark,
    val RIGHT_INDEX: Landmark, val LEFT_THUMB: Landmark, val RIGHT_THUMB: Landmark,

    // רגליים
    val LEFT_HIP: Landmark, val RIGHT_HIP: Landmark, val LEFT_KNEE: Landmark,
    val RIGHT_KNEE: Landmark, val LEFT_ANKLE: Landmark, val RIGHT_ANKLE: Landmark,
    val LEFT_HEEL: Landmark, val RIGHT_HEEL: Landmark, val LEFT_FOOT_INDEX: Landmark,
    val RIGHT_FOOT_INDEX: Landmark
) {
    companion object {
        /**
         * פונקציה שמקבלת רשימה של 33 נקודות ומחזירה אובייקט Pose מסודר.
         * @param landmarks רשימה של 33 נקודות ציון שהתקבלה מהמודל.
         * @return אובייקט Pose שבו ניתן לגשת לכל נקודה לפי שם.
         */
        fun fromLandmarkList(landmarks: List<Landmark>): Pose {
            // בדיקת בטיחות לוודא שקיבלנו רשימה בגודל הנכון
            require(landmarks.size == 33) { "נדרשת רשימה עם 33 נקודות ציון בדיוק." }

            return Pose(
                NOSE = landmarks[0], LEFT_EYE_INNER = landmarks[1], LEFT_EYE = landmarks[2],
                LEFT_EYE_OUTER = landmarks[3], RIGHT_EYE_INNER = landmarks[4], RIGHT_EYE = landmarks[5],
                RIGHT_EYE_OUTER = landmarks[6], LEFT_EAR = landmarks[7], RIGHT_EAR = landmarks[8],
                MOUTH_LEFT = landmarks[9], MOUTH_RIGHT = landmarks[10],

                LEFT_SHOULDER = landmarks[11], RIGHT_SHOULDER = landmarks[12], LEFT_ELBOW = landmarks[13],
                RIGHT_ELBOW = landmarks[14], LEFT_WRIST = landmarks[15], RIGHT_WRIST = landmarks[16],
                LEFT_PINKY = landmarks[17], RIGHT_PINKY = landmarks[18], LEFT_INDEX = landmarks[19],
                RIGHT_INDEX = landmarks[20], LEFT_THUMB = landmarks[21], RIGHT_THUMB = landmarks[22],

                LEFT_HIP = landmarks[23], RIGHT_HIP = landmarks[24], LEFT_KNEE = landmarks[25],
                RIGHT_KNEE = landmarks[26], LEFT_ANKLE = landmarks[27], RIGHT_ANKLE = landmarks[28],
                LEFT_HEEL = landmarks[29], RIGHT_HEEL = landmarks[30], LEFT_FOOT_INDEX = landmarks[31],
                RIGHT_FOOT_INDEX = landmarks[32]
            )
        }
    }
}
