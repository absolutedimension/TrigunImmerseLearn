# TrigunImmerseLearn — VR Science Education with AI Voice Tutor

**An immersive VR science classroom for Meta Quest 3** — students explore 3D Biology, Chemistry, and Physics lessons with a live AI voice tutor ("Professor Nova") answering questions in real time.

**Status: Alpha on Meta Horizon Store** — built with Meta Spatial SDK 0.9.2 (Android-native XR).

Built by [Deepak Kumar](https://github.com/absolutedimension), Founder-CTO, TrigunAI Innovations.

---

## What It Does

```
Student enters VR classroom
        │
        ▼
Subject menu → Biology / Chemistry / Math / Physics
        │
        ▼
3D lesson module loads (procedurally generated GLB assets)
        │
  ┌─────┴─────┐
  ▼           ▼
Lesson   Professor Nova (AI Voice Agent)
steps    • Real-time speech recognition
         • GPT-4o / LLM reasoning
         • Azure Neural TTS response
         • Displayed in VoiceAgentPanel
```

- **3D science models** — cells, molecules, geometric shapes, torque diagrams — generated with Blender Python API and loaded as GLB files in-headset
- **Professor Nova** — always-on AI voice panel; ask anything about the lesson, get an explanation in your ear, in your language
- **Multi-subject** — Biology (cells, DNA), Chemistry (molecules, reactions), Math (geometry, calculus), Physics (torque, waves)
- **Lesson progression** — structured `LessonModule` / `LessonStep` system with step-by-step 3D walkthroughs

---

## Architecture

```
MainActivity (Meta Spatial SDK AppSystemActivity)
      │
      ├── SubjectMenuPanel       — VR floating menu (Biology / Chemistry / Math)
      ├── LessonModule system    — LessonStep data classes, sequenced 3D walkthroughs
      ├── GLXFManager            — GLXF scene graph, loads procedural GLB assets
      │
      └── VoiceAgentPanel        — floating panel, always accessible
            │
            └── VoiceAgentClient
                  ├── Speech recognition (Android TTS)
                  ├── LLM call (subject-contexted system prompt)
                  └── Azure Neural TTS playback
```

**Stack:** Kotlin · Meta Spatial SDK 0.9.2 · Android Compose · Gradle Kotlin DSL · Azure OpenAI · Android TTS

---

## Key Files

| File | Purpose |
|------|---------|
| `app/src/.../MainActivity.kt` | XR session init, entity component system setup |
| `app/src/.../VoiceAgentPanel.kt` | Floating AI tutor UI panel in VR space |
| `app/src/.../VoiceAgentClient.kt` | Voice pipeline: STT → LLM → TTS |
| `app/src/.../BiologyLessonModuleData.kt` | Cell biology lesson steps + 3D asset refs |
| `app/src/.../ChemistryModuleData.kt` | Molecular chemistry lessons |
| `app/src/.../MathModuleData.kt` | Geometry and calculus visual modules |
| `blender_bio_generator.py` | Generates biology 3D assets (cells, DNA) headlessly via `bpy` |
| `blender_chm_generator.py` | Generates molecule/chemistry GLB models |
| `blender_physics_generator.py` | Generates torque, wave physics visualizations |
| `blender_teacher_generator.py` | Generates teacher avatar + classroom set |

---

## 3D Asset Pipeline

```
Blender Python (headless bpy)
      │
      ├── blender_bio_generator.py   → cells.glb, dna_helix.glb
      ├── blender_chm_generator.py   → water_molecule.glb, benzene.glb
      ├── blender_physics_generator.py → torque_arm.glb, wave_sim.glb
      └── blender_teacher_generator.py → professor_nova.glb
                    │
                    ▼
              /app/src/main/assets/   (bundled into APK)
                    │
                    ▼
           GLXFManager.loadGLXF()     (runtime loading in Quest)
```

All 3D content is procedurally generated — no manual modeling. Scripts run headlessly on Mac/EC2 and output optimized GLB files ready for Meta Spatial SDK.

---

## Build & Deploy

### Prerequisites
- Android Studio Hedgehog or later
- Meta Quest 3 with developer mode enabled
- Meta Spatial SDK 0.9.2 (included as local dependencies)

### Build
```bash
git clone https://github.com/absolutedimension/TrigunImmerseLearn
cd TrigunImmerseLearn

# Open in Android Studio → File → Open
# Build → Make Project
# Run → select your Quest device
```

Or via Gradle:
```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

### Deploy to Meta Alpha
```bash
# Set env vars (never hardcode secrets)
export META_APP_ID=your_app_id
export META_APP_SECRET=your_app_secret

ovr-platform-util upload-quest-build \
  --app-id "$META_APP_ID" \
  --app-secret "$META_APP_SECRET" \
  --apk app/build/outputs/apk/release/app-release.apk \
  --channel ALPHA
```

---

## AI Voice Agent Setup

The voice agent panel connects to a backend that wraps your LLM of choice. Required env vars:

```env
AZURE_OPENAI_ENDPOINT=https://your-resource.openai.azure.com/
AZURE_OPENAI_API_KEY=your_key_here
AZURE_SPEECH_KEY=your_speech_key
AZURE_SPEECH_REGION=eastus
```

---

## Related Projects

| Repo | Connection |
|------|-----------|
| [Blender-Antigravity](https://github.com/absolutedimension/Blender-Antigravity) | Core Blender Python asset pipeline (shared tooling) |
| [NvidiaSimSetup](https://github.com/absolutedimension/NvidiaSimSetup) | RL training → ONNX → GLB pipeline (drone assets) |
| [TrigunWorkspaceVR](https://github.com/absolutedimension/TrigunWorkspaceVR) | Sister MR data visualization app (same SDK) |
| [HearMeNowVoiceAgent](https://github.com/absolutedimension/HearMeNowVoiceAgent) | Voice agent backend (shared architecture) |

---

## Author

**Deepak Kumar** — Founder-CTO, TrigunAI Innovations · NVIDIA Inception Member  
[github.com/absolutedimension](https://github.com/absolutedimension) · dkrai.action@gmail.com
