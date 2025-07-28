import React from 'react';
import { requireNativeComponent, Platform, View, Text, StyleSheet } from 'react-native';

// REACT_CLASS הוא השם שהגדרנו ב-CameraPreviewManager.kt
const RNCameraPreview = Platform.select({
    android: requireNativeComponent('CameraPreview'),
    // iOS: כאן נוסיף את רכיב ה-iOS Native UI Component אם ניצור אותו
    default: () => null, // או רכיב חלופי לפלטפורמות אחרות
});

// קומפוננטת עטיפה עבור ה-Native UI Component
export default function CameraView() {
    if (Platform.OS !== 'android') {
        return (
            <View style={styles.container}>
                <Text style={styles.text}>רכיב המצלמה הנייטיבי זמין רק באנדרואיד.</Text>
            </View>
        );
    }

    return (
        <View style={styles.container}>
            {/* כאן נציג את ה-Native UI Component */}
            <RNCameraPreview style={styles.cameraPreview} />
            {/* כאן תוכל להוסיף כפתורים או פקדים נוספים,
          לדוגמה, אם תחשוף מתודה ל-toggleCamera
          תוכל להוסיף כאן כפתור שיקרא לה */}
        </View>
    );
}

const styles = StyleSheet.create({
    container: {
        flex: 1,
        backgroundColor: 'black',
    },
    cameraPreview: {
        flex: 1, // גורם לתצוגת המצלמה למלא את כל השטח הזמין
    },
    text: {
        color: 'white',
        fontSize: 18,
        textAlign: 'center',
        marginTop: 50,
    }
});
