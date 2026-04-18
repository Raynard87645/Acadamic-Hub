# AcadamicHub — Course Management UI Wireframe

If the app crashes when opening screens, it’s usually because one or more of the required Android resource files (layouts/drawables/colors/themes) were not added to the project.

This project includes a “Today + Weekly Calendar” wireframe UI implemented in `HomeFragment`. Below is the complete set of files that must exist for the UI to inflate correctly.

## Required layout files
- `app/src/main/res/layout/fragment_home.xml`
  - Implements the university logo placeholder, “Today” dashboard, weekly calendar wireframe, notification badges, and office hours icons.
- `app/src/main/res/layout/fragment_gallery.xml`
  - Updates the Gallery page so it displays visible content.
- `app/src/main/res/layout/fragment_slideshow.xml`
  - Updates the Slideshow page so it displays visible content.

## Required code file
- `app/src/main/java/com/ncu/acadamichub/ui/home/HomeFragment.kt`
  - Must inflate `FragmentHomeBinding` and return `binding.root` (no additional missing views).

## Required theme / color files (navy + gold palette)
- `app/src/main/res/values/colors.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/values-night/themes.xml`

These must be consistent: the night theme must not reference removed colors (e.g. `purple_200`, `teal_200`), otherwise the build/device load can fail.

## Required drawable assets (UI shapes, icons, and background)
Create/ensure these files exist exactly at the paths below:

- `app/src/main/res/drawable/bg_campus_gradient.xml`
- `app/src/main/res/drawable/bg_campus_wireframe.xml`
- `app/src/main/res/drawable/bg_badge_red.xml`
- `app/src/main/res/drawable/bg_segment_selected.xml`
- `app/src/main/res/drawable/bg_segment_unselected.xml`
- `app/src/main/res/drawable/bg_pill_gold_outline.xml`
- `app/src/main/res/drawable/bg_book_button.xml`
- `app/src/main/res/drawable/bg_office_hours_slot.xml`
- `app/src/main/res/drawable/bg_class_block_blue.xml`
- `app/src/main/res/drawable/bg_class_block_teal.xml`
- `app/src/main/res/drawable/bg_class_block_navy.xml`

Icons used by the wireframe:
- `app/src/main/res/drawable/ic_university_logo_placeholder.xml`
- `app/src/main/res/drawable/ic_map_pin.xml`
- `app/src/main/res/drawable/ic_video_camera.xml`
- `app/src/main/res/drawable/ic_bell_notification.xml`

## If you still crash on-device
1. Open Android Studio → **Logcat**
2. Copy the full `FATAL EXCEPTION` section including the lines starting with `Caused by:`
3. Paste it here (the `Binary XML file line ...` / `Unable to start activity` part is especially helpful)

Missing/incorrect resources normally show up as a resource inflation failure (layout line number + missing drawable/color).

## Firebase setup (required for auth/booking/notifications)

The app now uses:
- Firebase Authentication (email/password)
- Cloud Firestore (users, classes, office hours, bookings, notifications)
- Firebase Cloud Messaging dependency (for push-ready setup)

### 1) Add your Firebase project config
1. Create a Firebase project in the Firebase Console.
2. Add Android app package: `com.ncu.acadamichub`.
3. Download `google-services.json`.
4. Place it at:
   - `app/google-services.json`

### 2) Enable products
- **Authentication** → Sign-in method → Email/Password → Enable
- **Cloud Firestore** → Create database (start in test mode during development)

### 3) Firestore collections used
- `users/{uid}`
  - `uid`, `name`, `email`, `role` (`student` or `teacher`)
- `class_sessions/{id}`
  - `courseName`, `professorName`, `dayOfWeek`, `startTime`, `endTime`, `location`
- `office_hour_slots/{id}`
  - `teacherId`, `teacherName`, `date`, `startTime`, `endTime`, `mode`, `locationOrLink`, `status`
- `bookings/{id}`
  - `slotId`, `teacherId`, `teacherName`, `studentId`, `studentName`, `status`, `date`, `startTime`, `endTime`, `mode`, `locationOrLink`
- `notifications/{id}`
  - `audience` (`students`, `teachers`, `all`, or specific `uid`), `title`, `message`, `createdAt`, `createdBy`

### 4) Suggested Firestore security rules (starter)
Use stricter rules before production, but this is a practical starter:

```txt
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function signedIn() { return request.auth != null; }
    function isTeacher() {
      return signedIn() &&
        get(/databases/$(database)/documents/users/$(request.auth.uid)).data.role == "teacher";
    }

    match /users/{uid} {
      allow read: if signedIn();
      allow create: if signedIn() && request.auth.uid == uid;
      allow update: if signedIn() && request.auth.uid == uid;
    }

    match /class_sessions/{doc} {
      allow read: if signedIn();
      allow create: if isTeacher();
      allow update, delete: if isTeacher();
    }

    match /office_hour_slots/{doc} {
      allow read: if signedIn();
      allow create, update, delete: if isTeacher();
    }

    match /bookings/{doc} {
      allow read: if signedIn();
      allow create: if signedIn();
      allow update: if signedIn();
    }

    match /notifications/{doc} {
      allow read: if signedIn();
      allow create: if signedIn();
    }
  }
}
```

### 5) Feature behavior implemented
- Settings:
  - Register/sign-in/sign-out with role (`student` or `teacher`)
  - Teacher can create class sessions
- Calendar:
  - Shows all class sessions from Firestore
- Courses:
  - Teacher creates office hour slots
  - Student requests booking from available slots
  - Teacher approves/rejects booking
- Notifications:
  - Auto-generated at key steps (new slot, booking request, booking decision, new class session)
  - Teacher can manually send notifications to students/teachers/all

