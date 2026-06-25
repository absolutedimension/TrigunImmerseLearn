# Drone Asset Handoff — for the MetaSpatialSDKTest Agent

**Date:** 2026-05-18
**From:** Deepak (working in NvidiaSimSetup workspace)
**For:** the Claude Code agent running in `/Users/deepakkumarrai/Documents/MetaSpatialSDKTest`

---

## What this asks for

Wire the NVIDIA Crazyflie 2.X quadcopter GLB into the existing Quest 3 Meta Spatial SDK app so it appears in VR, then build and upload to ALPHA channel.

The GLB is already in place. You just need to add Kotlin to spawn it, bump versionCode, build, and upload.

---

## Why this matters (one paragraph of context)

We're building a drone-training pipeline in a sister project (`NvidiaSimSetup`). It trains a PPO policy in Isaac Sim on AWS, then needs a way to *visually evaluate* the trained drone. The original plan was MP4 over DCV — but DCV times out from India to us-east-1, and Isaac Sim's `--video` flag is broken on driver 595. So we're pivoting: instead of MP4, we use **this Quest app** as the visual-eval layer. Step 1 is just "can we see the drone GLB in VR." Steps 2+ later wire in trajectory animation from trained policies.

---

## What's already done

| Item | Status |
|---|---|
| Crazyflie USD (`cf2x.usd`, NVIDIA Bitcraze model) sourced from Isaac Sim 6.0 container | ✅ |
| Converted USD → GLB via Blender 4.5 (4 rotor primitives, glTF 2.0 binary, 250 KB) | ✅ |
| **GLB placed at `app/src/main/assets/drone/cf2x.glb`** | ✅ |
| Kotlin spawn code | ⏳ you do this |
| versionCode bump + Gradle build | ⏳ you do this |
| ovr-platform-util upload to ALPHA | ⏳ you do this |

---

## Verify the asset is there

```bash
ls -lh /Users/deepakkumarrai/Documents/MetaSpatialSDKTest/app/src/main/assets/drone/cf2x.glb
# Should show: -rw-r--r--  ...  250K ...  cf2x.glb
```

If missing, it's also at `ubuntu@54.88.204.237:/tmp/cf2x.glb` on the AWS box (re-scp with the trigunai pem if needed).

---

## Step 1 — Add the spawn code to `MainActivity.kt`

Follow the existing patterns documented in `CLAUDE.md` (Primitives 2/3/6 — `safeMesh`, `Entity.create`, `onGeneralTick` ambient animation). The drone should hover slightly + slowly yaw so all four rotors are visible to the user.

### Where to add fields

Near the top of the `MainActivity` class, next to your other `Entity?` references:

```kotlin
private var droneEntity: Entity? = null
private val droneAnchorPos = Vector3(0f, 1.2f, -2.0f)   // 2m in front of user, ~chest height
```

### Where to add the spawn call

In your scene-spawn block (same place where other GLBs like skyboxes / base model / anatomy assets are spawned):

```kotlin
val drone = Entity.create()
safeMesh("apk:///drone/cf2x.glb")?.let { drone.setComponent(it) }
drone.setComponent(
    Transform(Pose(droneAnchorPos, Quaternion(1f, 0f, 0f, 0f)))
)
// Real Crazyflie is ~10cm — scale to ~50cm for VR visibility
drone.setComponent(Scale(Vector3(5f, 5f, 5f)))
droneEntity = drone
```

### Where to add the ambient hover

Inside `onGeneralTick` (next to the orb/ray ambient blocks):

```kotlin
droneEntity?.let { ent ->
    val t = ambientTimer
    val bobY   = 0.08f * sin(t * 2.0f)         // vertical hover bob
    val driftX = 0.15f * sin(t * 0.7f)         // gentle side drift
    val yaw    = (t * 30f) % 360f              // slow yaw so all 4 rotors visible
    val q      = Quaternion.fromAxisAngle(Vector3(0f, 1f, 0f), yaw)
    val pos    = Vector3(
        droneAnchorPos.x + driftX,
        droneAnchorPos.y + bobY,
        droneAnchorPos.z
    )
    ent.setComponent(Transform(Pose(pos, q)))
}
```

> If your `ambientTimer` is named differently (`tickTime`, `elapsed`, etc.), use whatever your other ambient effects use.

---

## Step 2 — Bump versionCode + versionName

`app/build.gradle.kts`:

```kotlin
versionCode = 8        // was 7 per CLAUDE.md
versionName = "1.8"    // was 1.7
```

Per CLAUDE.md: **always bump versionCode before upload**, or `ovr-platform-util` rejects the build.

---

## Step 3 — Build

```bash
cd /Users/deepakkumarrai/Documents/MetaSpatialSDKTest
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew assembleRelease
```

Expected output: `app/build/outputs/apk/release/app-release.apk` — should still be well under 1.1 GB (CLAUDE.md's hard limit). Adding 250 KB doesn't move the needle.

If the build fails on the new code, the usual culprits per CLAUDE.md:
- Wrong field name (`title` vs `label`, `priority` vs `importance`)
- Wrong collection shape (`graph.districts` is already flat, not nested)
- Missing import for `sin` / `Quaternion.fromAxisAngle`

---

## Step 4 — Upload to ALPHA

```bash
"/Users/deepakkumarrai/Library/Application Support/odh/ovr-platform-util" upload-quest-build \
  --app-id <APP_ID> \
  --app-secret <APP_SECRET> \
  --apk app/build/outputs/apk/release/app-release.apk \
  --channel ALPHA
```

> **App ID and App Secret are still TODO in CLAUDE.md.** If the user knows them, fill in. If not, this is the blocker — flag it and stop here so they can grab the credentials from Meta Developer Hub.

---

## What success looks like (in VR)

When the user puts on Quest 3 and opens the ALPHA build, they should see:
- Their existing skybox + base model (unchanged)
- **The Crazyflie quadcopter floating ~2 m in front of their spawn position**, ~50 cm wide
- 4 visible rotors (`ccw_prop`, `cw_prop`, `ccw_prop.001`, `cw_prop.001` from the GLB)
- Gentle hover + slow yaw rotation so all sides of the drone are visible

If it appears as a flat white blob: that's the OPAQUE / blend_method bug from CLAUDE.md PRIMITIVE 1 — but unlikely here since we did NOT touch shaders; we exported with default PBR via `usd_to_glb.py`. If it happens anyway, the fallback is to re-export from the source `.usd` with explicit `OPAQUE` blend on every material.

If it appears as a tiny dot: bump the Scale from `5f` to `10f`.

If it doesn't appear at all: check Logcat for `"safeMesh"` errors — the GLB path is `apk:///drone/cf2x.glb` (note three slashes after `apk:`, this is the SDK convention used by all other meshes in this project).

---

## What comes next (so you know where this is heading)

Phase 2 of the drone pipeline (still in NvidiaSimSetup): train a PPO policy on AWS, export the (x, y, z, yaw) trajectory as JSON, bake an **animated** GLB where the Crazyflie follows the trained policy's path. Drop that GLB in `assets/drone/cf2x_trained.glb`, swap the spawn `safeMesh` URI, and the user watches the trained drone fly its learned A→B trajectory in VR.

The animated GLB will need `export_animations=True` (which `usd_to_glb.py` already sets) plus the action pushed to an NLA strip per CLAUDE.md PRIMITIVE 3.

You don't need to do that step now — just ship the static drone first so the VR-eval loop is validated.

---

## Source asset details (for reference)

- Source USD: `cf2x.usd` (213 KB, USD crate v0.8.0) from `/tmp/Assets/Isaac/6.0/Isaac/Robots/Bitcraze/Crazyflie/` inside the `isaaclab` container on AWS instance `i-047ebf759f2386e71` (TrigunAI-Omniverse)
- Conversion: Blender 4.5.5 LTS, `usd_to_glb.py` with `--max-texture 1024` (no decimation needed; the model is already low-poly)
- Output: 250 KB GLB, 4 primitives, embedded textures, JPEG quality auto
- Tested rendering with NVIDIA OVRTX renderer — clean Crazyflie visible from third-person camera (see `NvidiaSimSetup/drone_demo_v2.mp4`)

---

## How to pick this up cleanly

If you're a fresh agent reading this for the first time, the minimum context you need:

1. Read this whole doc (you're doing it)
2. Glance at `CLAUDE.md` in this folder — specifically PRIMITIVE 2/3/6 (spawn / animate patterns)
3. Open `app/src/main/java/com/example/spatial/MainActivity.kt` and locate the existing scene-spawn block + `onGeneralTick`
4. Apply the three Kotlin snippets above, mirroring the surrounding code style
5. Bump versionCode → build → upload (or stop before upload if App ID/Secret aren't filled in)

You don't need to know anything about Isaac Sim, AWS, or the training pipeline. This task is purely "add one GLB + 20 lines of Kotlin to an existing working Quest app."

— end of handoff
