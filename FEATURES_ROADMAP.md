# AEye - "Mouth" Branch Roadmap

This document outlines the core features for the **AEye** accessibility service, focusing on screen reading, voice feedback, and making smartphone navigation seamless for blind users.

## 1. AI-Powered Image & Scene Description [COMPLETED]
*   **Goal:** Provide descriptive audio for images and complex visual elements.
*   **Implementation:** Integrate on-device vision models (Gemini Nano or ML Kit) to analyze screen captures and describe content.
*   **Benefit:** Moves beyond "Unlabelled Button" to "Button showing a sunset over mountains."
*   **Requirements:**
    *   `AeyeAccessibilityService` implementation.
    *   `accessibility_service_config.xml` with `canRetrieveWindowContent` and `canTakeScreenshot`.
    *   Google ML Kit (Object Detection/Image Labeling) or Gemini Nano dependencies.
    *   Text-to-Speech (TTS) engine integration.
*   **Steps:**
    1.  [x] Create `accessibility_service_config.xml`.
    2.  [x] Implement `AeyeAccessibilityService.kt` basic skeleton.
    3.  [x] Add ML Kit/AI dependencies to `build.gradle.kts`.
    4.  [x] Implement screen capture/node analysis logic.
    5.  [x] Integrate AI model to generate descriptions.
    6.  [x] Implement TTS to speak the AI-generated description.

## 2. Haptic Navigation Feedback
*   **Goal:** Use touch feedback to create a tactile map of the UI.
*   **Implementation:** Define specific vibration patterns for different UI types (buttons vs. text fields) and screen boundaries.
*   **Benefit:** Allows users to "feel" the layout while they hear the content.

## 3. Contextual Action Suggestions
*   **Goal:** Anticipate user needs and provide shortcuts.
*   **Implementation:** Analyze current screen state (e.g., checkout page) and offer voice prompts like "Confirm Order?" or "Add New Address?".
*   **Benefit:** Speeds up multi-step processes significantly.

## 4. Priority Information Filtering
*   **Goal:** Read what matters first.
*   **Implementation:** Algorithmically identify "Main Content" nodes in the Accessibility tree and skip decorative or redundant metadata.
*   **Benefit:** Saves time and reduces cognitive fatigue.

## 5. Gesture-to-Voice Shortcuts
*   **Goal:** Quick access to advanced reading tools.
*   **Implementation:** Map custom multi-finger gestures to functions like "Summarize Page," "Read Prices," or "Find Search Bar."
*   **Benefit:** Power-user tools for efficient information gathering.

## 6. Dynamic Volume & Speed Control
*   **Goal:** Clarity in any environment.
*   **Implementation:** Use microphone input to detect ambient noise and automatically adjust TTS (Text-to-Speech) volume and speed.
*   **Benefit:** Ensures the app is always audible without manual adjustments.

---

### Implementation Status
- [x] `AeyeAccessibilityService` Basic Setup (Manifest added)
- [x] `accessibility_service_config.xml` Definition
- [x] Feature 1: AI Image Description [COMPLETED]
- [ ] Feature 2: Haptic Feedback
- [ ] Feature 3: Contextual Suggestions
- [ ] Feature 4: Priority Filtering
- [ ] Feature 5: Gesture Shortcuts
- [ ] Feature 6: Dynamic Volume
