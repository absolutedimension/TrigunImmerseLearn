package com.example.spatial

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.SpatialFeature
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.ReferenceSpace
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.Grabbable
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.Panel
import com.meta.spatial.toolkit.PanelRegistration
import com.meta.spatial.toolkit.ScenePlane
import com.meta.spatial.toolkit.UIPanelSettings
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.ViewPanelRegistration
import com.meta.spatial.vr.VRFeature
import com.meta.spatial.debugtools.HotReloadFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : AppSystemActivity(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val mLifecycleRegistry = LifecycleRegistry(this)
    private val mViewModelStore = ViewModelStore()
    private val mSavedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = mLifecycleRegistry
    override val viewModelStore: ViewModelStore get() = mViewModelStore
    override val savedStateRegistry: SavedStateRegistry get() = mSavedStateRegistryController.savedStateRegistry

    // Shared state reactive across all panels
    private var selectedLayer by mutableStateOf<String?>(null)
    private var lastAction by mutableStateOf("App launched")
    private var rotationY by mutableStateOf(0f)
    private var headPosition by mutableStateOf(Triple(0f, 0f, 0f))
    private var liveTransform by mutableStateOf("Grab model to read...")
    private var isVRMode by mutableStateOf(false)
    private var activeCourse by mutableStateOf<Subject?>(ALL_SUBJECTS.find { it.isActive })

    // Lesson module state
    private var activeLessonModule by mutableStateOf<LessonModule?>(null)
    private var currentLessonStep by mutableStateOf(0)
    private val lessonEntities = mutableMapOf<String, Entity>()
    
    // Interactive Physics Simulation State
    private var physicsV = 1.0f
    private var physicsB = 1.0f
    private var physicsQ = 1
    private var particleAnimationJob: kotlinx.coroutines.Job? = null
    private var emWaveAnimationJob: kotlinx.coroutines.Job? = null
    private var torqueAnimationJob: kotlinx.coroutines.Job? = null

    private val layerEntities = mutableMapOf<String, Entity>()
    // cc5 anatomy assets — human_atanomy.glb is the primary model loaded at scene start
    private val layers = listOf(
        "cc5/human_atanomy.glb",
        "cc5/red_blood_cell.glb",
        "cc5/x_ray_human.glb"
    )

    // Fixed spawn coordinates (positioned by setViewOrigin offset -1.5m behind user)
    private val ANATOMY_POS = Vector3(0f, 0.05f, -0.6f)    // Anatomy models (origin at feet)
    private val PHYSICS_POS = Vector3(0f, 1.1f, -0.7f)     // Physics models (origin at center, chest height)
    private val MENU_POS = Vector3(-0.9f, 1.0f, -0.4f)    // Left & 50% closer (1.1m away)
    private val DEBUG_POS = Vector3(1.0f, 1.6f, -0.5f)    // Right & closer (1.0m away)

    // Highlight constants
    private val HIGHLIGHT_SCALE = Vector3(5f, 5f, 5f)
    private val NORMAL_SCALE = Vector3(1f, 1f, 1f)
    private val HIGHLIGHT_POS = Vector3(0f, 0.05f, -0.9f) // Very close (0.6m away), center
    private val SIDE_POS = Vector3(1.4f, 0.05f, 0f)       // Pushed right and back

    // Telemetry proved Identity (w=1) is already upright!
    // We just need to spin it 180° on Y to face the user.
    private var currentSpawnRotation = Quaternion(0f, 0f, 1f, 0f)
    private var currentSpawnPos = Triple(ANATOMY_POS.x, ANATOMY_POS.y, ANATOMY_POS.z)

    private var menuEntity: Entity? = null
    private var debugEntity: Entity? = null
    private var environmentEntity: Entity? = null
    private var legendEntity: Entity? = null

    // Crazyflie drone
    private var droneEntity: Entity? = null
    private val droneAnchorPos = Vector3(0f, 1.2f, -2.0f)
    private var droneAnimationJob: kotlinx.coroutines.Job? = null

    // AI Voice Teacher Client
    private val voiceAgentClient by lazy {
        VoiceAgentClient(this)
    }

    // Current subject label displayed on the voice panel
    private var currentSubjectLabel by mutableStateOf("")

    companion object {
        const val PANEL_MENU_ID = 111
        const val PANEL_DEBUG_ID = 222
        const val PANEL_LEGEND_ID = 333
        const val PANEL_VOICE_ID = 444
        const val REQUEST_MIC_PERMISSION = 1001
    }

    override fun registerFeatures(): List<SpatialFeature> {
        return listOf(VRFeature(this), HotReloadFeature(this))
    }

    override fun registerPanels(): List<PanelRegistration> {
        return listOf(
            ViewPanelRegistration(
                PANEL_MENU_ID,
                { _, context ->
                    androidx.compose.ui.platform.ComposeView(context).also { cv ->
                        cv.setViewTreeLifecycleOwner(this@MainActivity)
                        cv.setViewTreeViewModelStoreOwner(this@MainActivity)
                        cv.setViewTreeSavedStateRegistryOwner(this@MainActivity)
                        cv.setContent {
                            WristMenuPanel(
                                activeCourse = activeCourse,
                                selectedLayer = selectedLayer,
                                onSelectPart = { part ->
                                    if (part.glbLayer != null) {
                                        highlightLayer(part.glbLayer)
                                        lastAction = "Selected: ${part.label}"
                                    } else {
                                        lastAction = "Coming soon: ${part.label}"
                                    }
                                },
                                rotationY = rotationY,
                                onRotate = { deg ->
                                    rotationY = deg
                                    updateRotation(deg)
                                },
                                // Lesson callbacks
                                lessonModule = activeLessonModule,
                                currentStep = currentLessonStep,
                                onStepChange = { step ->
                                    currentLessonStep = step
                                    updateLessonStep(step)
                                },
                                onBackToMenu = {
                                    unloadLessonModule()
                                },
                                onParamChange = { v, b, q ->
                                    physicsV = v
                                    physicsB = b
                                    physicsQ = q
                                    updatePhysicsVectors()
                                    pushContextToVoiceAgent()
                                }
                                )
                        }
                    }
                },
                settingsCreator = { _ ->
                    UIPanelSettings()
                },
                panelSetupWithRootView = { _, _, _ -> }
            ),
            ViewPanelRegistration(
                PANEL_DEBUG_ID,
                { _, context ->
                    androidx.compose.ui.platform.ComposeView(context).also { cv ->
                        cv.setViewTreeLifecycleOwner(this@MainActivity)
                        cv.setViewTreeViewModelStoreOwner(this@MainActivity)
                        cv.setViewTreeSavedStateRegistryOwner(this@MainActivity)
                        cv.setContent {
                            SubjectMenuPanel(
                                onSelectSubject = { subject ->
                                    if (subject.isActive) {
                                        activeCourse = subject
                                        currentSubjectLabel = "📚 ${subject.category} — ${subject.title.split("—").first().trim()}"
                                        
                                        // Reset specific states on subject change
                                        selectedLayer = null
                                        
                                        // Check if this is a lesson-based course
                                        val lessonMod = PHYSICS_MODULES[subject.id] ?: CHEMISTRY_MODULES[subject.id] ?: BIOLOGY_LESSON_MODULES[subject.id] ?: MATH_MODULES[subject.id]
                                        if (lessonMod != null) {
                                            loadLessonModule(lessonMod)
                                        } else {
                                            // Non-lesson course (e.g., Biology Anatomy)
                                            unloadLessonModule()
                                            showAnatomyModels()
                                        }
                                        lastAction = "Opened: ${subject.title}"
                                    }
                                },
                                isVRMode = isVRMode,
                                onToggleVR = {
                                    isVRMode = !isVRMode
                                    scene.enablePassthrough(!isVRMode)
                                    // Show/hide environment when toggling VR mode
                                    environmentEntity?.setComponent(
                                        com.meta.spatial.toolkit.Scale(
                                            if (isVRMode) Vector3(1f, 1f, 1f) else Vector3(0f, 0f, 0f)
                                        )
                                    )
                                    lastAction = if (isVRMode) "Entered Virtual Lab" else "Restored Passthrough"
                                    pushContextToVoiceAgent()
                                }
                            )
                        }
                    }
                },
                settingsCreator = { _ -> UIPanelSettings() },
                panelSetupWithRootView = { _, _, _ -> }
            ),
            ViewPanelRegistration(
                PANEL_LEGEND_ID,
                { _, context ->
                    androidx.compose.ui.platform.ComposeView(context).also { cv ->
                        cv.setViewTreeLifecycleOwner(this@MainActivity)
                        cv.setViewTreeViewModelStoreOwner(this@MainActivity)
                        cv.setViewTreeSavedStateRegistryOwner(this@MainActivity)
                        cv.setContent {
                            LegendPanel(activeModule = activeLessonModule)
                        }
                    }
                },
                settingsCreator = { _ -> UIPanelSettings() },
                panelSetupWithRootView = { _, _, _ -> }
            ),
            ViewPanelRegistration(
                PANEL_VOICE_ID,
                { _, context ->
                    androidx.compose.ui.platform.ComposeView(context).also { cv ->
                        cv.setViewTreeLifecycleOwner(this@MainActivity)
                        cv.setViewTreeViewModelStoreOwner(this@MainActivity)
                        cv.setViewTreeSavedStateRegistryOwner(this@MainActivity)
                        cv.setContent {
                            VoiceAgentPanel(
                                voiceClient = voiceAgentClient,
                                currentSubjectLabel = currentSubjectLabel
                            )
                        }
                    }
                },
                settingsCreator = { _ -> UIPanelSettings() },
                panelSetupWithRootView = { _, _, _ -> }
            )
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        mSavedStateRegistryController.performRestore(savedInstanceState)
        super.onCreate(savedInstanceState)
        mLifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        // Panels are spawned in 3D space via onSceneReady — no setContentView needed

        // Request RECORD_AUDIO permission at runtime — required for the voice agent
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_MIC_PERMISSION
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MIC_PERMISSION &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            // Permission just granted — reconnect the voice agent so it can use the mic
            android.util.Log.d("MainActivity", "RECORD_AUDIO granted — reconnecting voice agent")
            voiceAgentClient.disconnect()
            voiceAgentClient.connect()
        }
    }

    override fun onSceneTick() {
        super.onSceneTick()
        val firstEntity = layerEntities.values.firstOrNull()
        if (firstEntity != null && firstEntity.hasComponent<Transform>()) {
            val q = firstEntity.getComponent<Transform>().transform.q
            liveTransform = "W:${fmt(q.w)} X:${fmt(q.x)}\nY:${fmt(q.y)} Z:${fmt(q.z)}"
        }
    }

    override fun onSceneReady() {
        super.onSceneReady()
        scene.setReferenceSpace(ReferenceSpace.LOCAL_FLOOR)
        scene.enablePassthrough(true)

        // Push the world origin 1.5m behind the user.
        // Objects at (0, y, 0) will appear 1.5m in front of the user.
        scene.setViewOrigin(0.0f, 0.0f, -1.5f, 0.0f)

        CoroutineScope(Dispatchers.Main).launch {
            // Load cc5 anatomy assets — human_atanomy.glb is shown by default; others start hidden
            val bodyPose = Pose(ANATOMY_POS, currentSpawnRotation)
            for (layer in layers) {
                try {
                    val assetStream = assets.open(layer)
                    assetStream.close()
                    val entity = Entity.create()
                    entity.setComponent(Mesh(Uri.parse("apk:///$layer")))
                    entity.setComponent(Transform(bodyPose))
                    entity.setComponent(com.meta.spatial.toolkit.Grabbable(type = com.meta.spatial.toolkit.GrabbableType.PIVOT_Y))
                    // Only the master anatomy model is visible at launch; others hidden
                    if (layer != "cc5/human_atanomy.glb") {
                        entity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
                    }
                    layerEntities[layer] = entity
                } catch (e: Exception) {
                    android.util.Log.w("AnatomyLoader", "Skipping missing asset: $layer")
                }
            }
            lastAction = "Human anatomy loaded"

            // Load Virtual Environment at full 1:1 real-world scale
            // Blender models map 1 unit to 1 meter natively.
            val envEntity = Entity.create()
            envEntity.setComponent(Mesh(Uri.parse("apk:///new_scene.glb")))
            envEntity.setComponent(Transform(Pose(Vector3(0f, 0f, 0f), Quaternion(1f, 0f, 0f, 0f))))
            // Start hidden — user toggles VR mode to reveal it
            envEntity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
            environmentEntity = envEntity
            lastAction = "Env mesh queued"

            // Wrist-style menu panel — left of center, slightly closer
            val mEntity = Entity.create()
            mEntity.setComponent(Panel(PANEL_MENU_ID))
            mEntity.setComponent(Transform(Pose(MENU_POS, Quaternion(1f, 0f, 0f, 0f))))
            mEntity.setComponent(Grabbable())
            menuEntity = mEntity

            // Debug HUD panel — right side, higher up
            val dEntity = Entity.create()
            dEntity.setComponent(Panel(PANEL_DEBUG_ID))
            dEntity.setComponent(Transform(Pose(DEBUG_POS, Quaternion(1f, 0f, 0f, 0f))))
            dEntity.setComponent(Grabbable())
            debugEntity = dEntity

            // Physics Legend panel — spawned instantly but scaled to 0 initially
            val lEntity = Entity.create()
            lEntity.setComponent(Panel(PANEL_LEGEND_ID))
            // Place it to the right of the physics model
            val legendPos = Vector3(PHYSICS_POS.x + 0.8f, PHYSICS_POS.y, PHYSICS_POS.z)
            lEntity.setComponent(Transform(Pose(legendPos, Quaternion(1f, 0f, 0f, 0f))))
            lEntity.setComponent(Grabbable())
            lEntity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
            legendEntity = lEntity

            // Voice Agent Panel — spawned to the right of the student, always visible
            val voicePos = Vector3(1.0f, 1.0f, -0.4f)
            val vEntity = Entity.create()
            vEntity.setComponent(Panel(PANEL_VOICE_ID))
            vEntity.setComponent(Transform(Pose(voicePos, Quaternion(1f, 0f, 0f, 0f))))
            vEntity.setComponent(Grabbable())

            // Crazyflie drone — 2m in front of user, chest height, scaled up for VR visibility
            val droneEnt = Entity.create()
            droneEnt.setComponent(Mesh(Uri.parse("apk:///drone/cf2x.glb")))
            droneEnt.setComponent(Transform(Pose(droneAnchorPos, Quaternion(1f, 0f, 0f, 0f))))
            droneEnt.setComponent(com.meta.spatial.toolkit.Scale(Vector3(5f, 5f, 5f)))
            droneEntity = droneEnt
            startDroneAnimation()
        }
    }

    private fun highlightLayer(targetLayer: String) {
        selectedLayer = targetLayer
        CoroutineScope(Dispatchers.Main).launch {
            for ((layerName, entity) in layerEntities) {
                if (layerName == targetLayer) {
                    // Selected model: show full size at anatomy position facing user
                    val currentTransform = entity.getComponent<Transform>()
                    entity.setComponent(Transform(Pose(ANATOMY_POS, currentTransform.transform.q)))
                    entity.setComponent(com.meta.spatial.toolkit.Scale(NORMAL_SCALE))
                } else {
                    // Other models: hide them — each cc5 model is a standalone view
                    entity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
                }
            }
            val partLabel = ALL_BODY_PARTS.find { it.glbLayer == targetLayer }?.label ?: targetLayer
            lastAction = "Viewing: $partLabel"
            pushContextToVoiceAgent()
        }
    }

    private fun updateRotation(deg: Float) {
        val rad = Math.toRadians(deg.toDouble()).toFloat()
        val s = sin(rad / 2f)
        val c = cos(rad / 2f)
        val rotationQ = Quaternion(c, 0f, s, 0f) // (w, x, y, z)
        
        // Combine with the base 0.7071 pitch (X-axis rotation)
        // Original spawnRotation is Quaternion(0.7071f, 0f, 0f, 0.7071f) -> w=0.7071, x=0, y=0, z=0.7071? 
        val finalQ = rotationQ * currentSpawnRotation

        CoroutineScope(Dispatchers.Main).launch {
            for (entity in layerEntities.values) {
                val currentTransform = entity.getComponent<Transform>()
                entity.setComponent(Transform(Pose(currentTransform.transform.t, finalQ)))
            }
            lastAction = "Rotated to ${deg.toInt()}°"
        }
    }

    private fun recenterLab() {
        // At runtime, tracking is reliable, so getViewerPose() works
        val headPose = scene.getViewerPose()
        val forward = headPose.q * Vector3(0f, 0f, 1f) // +Z is forward in Meta SDK
        val right = headPose.q * Vector3(1f, 0f, 0f)

        // Place models 0.9m in front, 0.8m below head (closer to floor)
        val sx = headPose.t.x + forward.x * 0.9f
        val sy = headPose.t.y - 0.8f
        val sz = headPose.t.z + forward.z * 0.9f
        currentSpawnPos = Triple(sx, sy, sz)

        // Face toward user using lookRotationAroundY
        val dirToUser = Vector3(headPose.t.x - sx, 0f, headPose.t.z - sz)
        val panelYawQ = Quaternion.lookRotationAroundY(dirToUser)
        currentSpawnRotation = Quaternion(0f, 0f, 1f, 0f) // 180° Y rotation to face user
        rotationY = 0f

        CoroutineScope(Dispatchers.Main).launch {
            for ((layerName, entity) in layerEntities) {
                entity.setComponent(Transform(Pose(
                    Vector3(sx, sy, sz),
                    currentSpawnRotation
                )))
            }

            // Menu: Left & 1.1m in front
            menuEntity?.setComponent(Transform(Pose(
                Vector3(
                    headPose.t.x + forward.x * 1.1f - right.x * 0.9f,
                    headPose.t.y - 0.2f,
                    headPose.t.z + forward.z * 1.1f - right.z * 0.9f
                ),
                panelYawQ
            )))

            // Debug HUD: Right & 1.0m in front
            debugEntity?.setComponent(Transform(Pose(
                Vector3(
                    headPose.t.x + forward.x * 1.0f + right.x * 1.0f,
                    headPose.t.y + 0.2f,
                    headPose.t.z + forward.z * 1.0f + right.z * 1.0f
                ),
                panelYawQ
            )))

            // Legend Panel: Keep relative to new spawn pos
            legendEntity?.setComponent(Transform(Pose(
                Vector3(sx + 0.8f, PHYSICS_POS.y, sz),
                currentSpawnRotation
            )))

            lastAction = "Lab recentered"
        }
    }

    private fun alignToWall() {
        CoroutineScope(Dispatchers.Main).launch {
            val wallEntities = com.meta.spatial.core.Query.where { has(ScenePlane.id) }.eval().filter { 
                it.getComponent<ScenePlane>().type.lowercase().contains("wall")
            }

            if (wallEntities.count() == 0) {
                lastAction = "No wall detected in room setup!"
                return@launch
            }

            // Pick the first detected wall for now
            val firstWall = wallEntities.first()
            val wallPlane = firstWall.getComponent<ScenePlane>()
            val wallTransform = firstWall.getComponent<Transform>()
            
            // Move all layers to be in front of the wall
            // The wall's transform pose.t is the center of the plane
            val targetPos = wallTransform.transform.t + (wallTransform.transform.q * Vector3(0f, 0f, 0.1f)) // 10cm offset from wall

            for (entity in layerEntities.values) {
                entity.setComponent(Transform(Pose(targetPos, wallTransform.transform.q * currentSpawnRotation)))
            }
            lastAction = "Aligned to wall: ${wallPlane.name}"
        }
    }

    private fun fmt(f: Float) = "%.2f".format(f)

    // ── Lesson Module Management ──

    private fun loadLessonModule(module: LessonModule) {
        // Hide anatomy models
        hideAnatomyModels()
        // Unload any previous lesson module
        clearLessonEntities()

        activeLessonModule = module
        currentLessonStep = 0

        CoroutineScope(Dispatchers.Main).launch {
            val phyPose = Pose(PHYSICS_POS, Quaternion(1f, 0f, 0f, 0f))
            var loadedCount = 0
            for (asset in module.allAssets) {
                try {
                    // Check if the asset file actually exists in the APK
                    val assetStream = assets.open(asset)
                    assetStream.close()

                    val entity = Entity.create()
                    entity.setComponent(Mesh(Uri.parse("apk:///$asset")))
                    entity.setComponent(Transform(phyPose))
                    entity.setComponent(com.meta.spatial.toolkit.Grabbable(type = com.meta.spatial.toolkit.GrabbableType.PIVOT_Y))
                    // Start hidden — step navigation controls visibility
                    entity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
                    lessonEntities[asset] = entity
                    loadedCount++
                } catch (e: Exception) {
                    // Asset doesn't exist yet — skip it gracefully
                    android.util.Log.w("LessonLoader", "Skipping missing asset: $asset")
                }
            }
            // Show Legend Panel
            legendEntity?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, 1f, 1f)))
            
            // Show assets for step 0
            updateLessonStep(0)
            lastAction = "Loaded ${module.name} ($loadedCount/${module.allAssets.size} assets)"
            pushContextToVoiceAgent()
        }
    }

    private fun unloadLessonModule() {
        clearLessonEntities()
        activeLessonModule = null
        currentLessonStep = 0
        voiceAgentClient.disconnect()
        // Hide Legend Panel
        legendEntity?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
        // Restore anatomy view
        showAnatomyModels()
        // Go back to Biology default
        activeCourse = ALL_SUBJECTS.find { it.isActive && it.category == "Biology" }
        lastAction = "Returned to menu"
    }

    private fun clearLessonEntities() {
        for (entity in lessonEntities.values) {
            entity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
        }
        lessonEntities.clear()
    }

    private fun updateLessonStep(step: Int) {
        val module = activeLessonModule ?: return
        if (step < 0 || step >= module.steps.size) return

        val visibleAssets = module.steps[step].visibleAssets

        CoroutineScope(Dispatchers.Main).launch {
            for ((asset, entity) in lessonEntities) {
                // Determine visibility scale first
                val baseScale = if (asset in visibleAssets) {
                    if (asset == "teaching_avatar.glb") Vector3(0.9f, 0.9f, 0.9f) else Vector3(1f, 1f, 1f)
                } else {
                    Vector3(0f, 0f, 0f)
                }
                
                // Determine position
                val targetPose = com.meta.spatial.core.Pose(PHYSICS_POS, com.meta.spatial.core.Quaternion(0f, 0f, 0f, 1f))

                // If it's the interactive lab mode, scale based on parameters (done in updatePhysicsVectors later)
                // but for now, just set the base bounds and transforms cleanly here.
                entity.setComponent(com.meta.spatial.toolkit.Scale(baseScale))
                entity.setComponent(com.meta.spatial.toolkit.Transform(targetPose))
            }
            
            // Start or stop simulation loop based on step
            // Start or stop simulation loop based on step
            if (module.id == "phy_1" && step == module.steps.size - 1) {
                updatePhysicsVectors()
                startParticleAnimation()
                emWaveAnimationJob?.cancel()
            } else if (module.id == "phy_2") {
                if (step == module.steps.size - 1) {
                    updateEMWaveVectors()
                } else {
                    // reset to base scales 1,1,1
                    lessonEntities["phy02_ewave.glb"]?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, 1f, 1f)))
                    lessonEntities["phy02_bwave.glb"]?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, 1f, 1f)))
                }
                particleAnimationJob?.cancel()
                torqueAnimationJob?.cancel()
                startEMWaveAnimation()
            } else if (module.id == "phy_3") {
                if (step == module.steps.size - 1) {
                    updateTorqueVectors()
                } else {
                    lessonEntities["phy03_arrow_f.glb"]?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, 1f, 1f)))
                    lessonEntities["phy03_arrow_tau.glb"]?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, 1f, 1f)))
                }
                particleAnimationJob?.cancel()
                emWaveAnimationJob?.cancel()
                startTorqueAnimation()
            } else {
                particleAnimationJob?.cancel()
                emWaveAnimationJob?.cancel()
                torqueAnimationJob?.cancel()
                // Reset particle to origin if not in sim
                lessonEntities["phy01_particle.glb"]?.setComponent(Transform(Pose(PHYSICS_POS, Quaternion(0f, 0f, 0f, 1f))))
                lessonEntities["phy02_ewave.glb"]?.setComponent(Transform(Pose(PHYSICS_POS, Quaternion(0f, 0f, 0f, 1f))))
                lessonEntities["phy02_bwave.glb"]?.setComponent(Transform(Pose(PHYSICS_POS, Quaternion(0f, 0f, 0f, 1f))))
                lessonEntities["phy03_rod.glb"]?.setComponent(Transform(Pose(PHYSICS_POS, Quaternion(0f, 0f, 0f, 1f))))
            }
            
            lastAction = "Step ${step + 1}: ${module.steps[step].title}"
            pushContextToVoiceAgent()
        }
    }

    private fun updatePhysicsVectors() {
        CoroutineScope(Dispatchers.Main).launch {
            val entityV = lessonEntities["phy01_arrow_v.glb"]
            val entityB = lessonEntities["phy01_arrow_b.glb"]
            val entityBGrid = lessonEntities["phy01_bfield.glb"]
            val entityF = lessonEntities["phy01_arrow_f.glb"]

            // Scale Velocity (+X direction)
            entityV?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(physicsV, 1f, 1f)))

            // Scale B-Field (+Y direction) for both the single arrow and the 5x5 grid
            entityB?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, physicsB, 1f)))
            entityBGrid?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, physicsB, 1f)))

            // Scale Force (+Z direction)
            val forceMag = physicsV * physicsB
            entityF?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, 1f, forceMag)))
            
            // Flip Force arrow if charge is negative (180deg around Y axis)
            if (entityF != null && entityF.hasComponent<Transform>()) {
                val baseQ = Quaternion(0f, 0f, 0f, 1f)
                val flippedQ = Quaternion(0f, 1f, 0f, 0f) // 180 on Y
                val targetQ = if (physicsQ < 0) flippedQ else baseQ
                entityF.setComponent(Transform(Pose(PHYSICS_POS, targetQ)))
            }
        }
    }

    private fun updateEMWaveVectors() {
        CoroutineScope(Dispatchers.Main).launch {
            val ewave = lessonEntities["phy02_ewave.glb"]
            val bwave = lessonEntities["phy02_bwave.glb"]
            
            // X-scale for frequency (wavelength = 1/f), Y/Z-scale for amplitude
            // physicsV represents frequency slider, physicsB represents amplitude slider
            val wavelengthScale = 1.0f / physicsV
            val ampScale = physicsB
            
            ewave?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(wavelengthScale, ampScale, ampScale)))
            bwave?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(wavelengthScale, ampScale, ampScale)))
        }
    }

    private fun startParticleAnimation() {
        particleAnimationJob?.cancel()
        particleAnimationJob = CoroutineScope(Dispatchers.Main).launch {
            val particle = lessonEntities["phy01_particle.glb"] ?: return@launch
            var t = 0f
            while (true) {
                // Radius r = m * v / (q * B). Arbitrary mass=0.5
                val r = 0.5f * physicsV / physicsB
                val omega = (physicsQ * physicsB) / 0.5f 
                
                // Particle paths in X-Z plane (since v is X, B is Y, Force is Z)
                val x = r * kotlin.math.sin(omega * t)
                val z = r * (1f - kotlin.math.cos(omega * t))
                val y = 0f 
                
                val pos = Vector3(
                    PHYSICS_POS.x + x,
                    PHYSICS_POS.y + y,
                    PHYSICS_POS.z + z
                )
                
                particle.setComponent(Transform(Pose(pos, Quaternion(0f, 0f, 0f, 1f))))
                
                t += 0.016f // ~60fps step
                delay(16)
            }
        }
    }



    private fun startEMWaveAnimation() {
        emWaveAnimationJob?.cancel()
        emWaveAnimationJob = CoroutineScope(Dispatchers.Main).launch {
            val ewave = lessonEntities["phy02_ewave.glb"] ?: return@launch
            val bwave = lessonEntities["phy02_bwave.glb"] ?: return@launch
            var t = 0f
            
            while (true) {
                // Wave propagation speed depends on frequency in our simple simulation.
                // Or we can just advance phase. We created a static standing wave (ribbon), 
                // so translating it along the X axis simulates a traveling wave!
                // Wavelength is 1.5. If we move it from X=0 to X=1.5 it completes a period.
                
                // physicsV is frequency (affects speed of phase shift). Default 1.0.
                val speed = 1.0f * (if (activeLessonModule?.id == "phy_2" && currentLessonStep == 3) physicsV else 1.0f)
                
                // Translate along X axis backwards to simulate travel
                val shiftX = -(t * speed) % 1.5f
                
                val pos = Vector3(
                    PHYSICS_POS.x + shiftX,
                    PHYSICS_POS.y,
                    PHYSICS_POS.z
                )
                
                val pose = Pose(pos, Quaternion(0f, 0f, 0f, 1f))
                
                if (ewave.hasComponent<com.meta.spatial.toolkit.Scale>() && ewave.getComponent<com.meta.spatial.toolkit.Scale>().scale.x > 0) {
                   ewave.setComponent(Transform(pose))
                }
                if (bwave.hasComponent<com.meta.spatial.toolkit.Scale>() && bwave.getComponent<com.meta.spatial.toolkit.Scale>().scale.x > 0) {
                   bwave.setComponent(Transform(pose))
                }

                t += 0.016f // ~60fps step
                delay(16)
            }
        }
    }

    private fun updateTorqueVectors() {
        CoroutineScope(Dispatchers.Main).launch {
            val arrowF = lessonEntities["phy03_arrow_f.glb"]
            val arrowTau = lessonEntities["phy03_arrow_tau.glb"]
            
            // Force magnitude maps to physicsV slider
            val fScale = physicsV
            
            // Angle maps to physicsB slider (degrees)
            val angleDeg = physicsB
            val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
            
            // Torque magnitude = r * F * sin(theta)
            val tauMag = 1.0f * fScale * kotlin.math.abs(kotlin.math.sin(angleRad))
            
            // Scale Force arrow (Y axis) and Torque arrow (Z axis)
            arrowF?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, fScale, 1f)))
            arrowTau?.setComponent(com.meta.spatial.toolkit.Scale(Vector3(1f, 1f, tauMag)))
        }
    }

    private fun startTorqueAnimation() {
        torqueAnimationJob?.cancel()
        torqueAnimationJob = CoroutineScope(Dispatchers.Main).launch {
            val rod = lessonEntities["phy03_rod.glb"] ?: return@launch
            val arrowR = lessonEntities["phy03_arrow_r.glb"] ?: return@launch
            val arrowF = lessonEntities["phy03_arrow_f.glb"] ?: return@launch
            val arrowTau = lessonEntities["phy03_arrow_tau.glb"] ?: return@launch
            var currentRodAngle = 0f
            
            while(true) {
                // Interactive parameters
                val fScale = if (activeLessonModule?.id == "phy_3" && currentLessonStep == 3) physicsV else 1.0f
                val angleDeg = if (activeLessonModule?.id == "phy_3" && currentLessonStep == 3) physicsB else 90.0f
                val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
                
                // Torque magnitude creates angular acceleration
                val torque = 1.0f * fScale * kotlin.math.sin(angleRad)
                
                // Let's just make it spin with velocity proportional to torque
                val angularVel = torque * 0.05f 
                currentRodAngle += angularVel
                
                // The rod rotates around Z axis (in X-Y plane)
                val rodRot = Quaternion(0f, 0f, kotlin.math.sin(currentRodAngle/2), kotlin.math.cos(currentRodAngle/2))
                val basePose = Pose(PHYSICS_POS, rodRot)
                
                rod.setComponent(Transform(basePose))
                arrowR.setComponent(Transform(basePose))
                
                // Position and rotation of force arrow in global space
                val forceRotGlobal = currentRodAngle + angleRad
                val fQ = Quaternion(0f, 0f, kotlin.math.sin((forceRotGlobal - Math.PI/2).toFloat()/2f), kotlin.math.cos((forceRotGlobal - Math.PI/2).toFloat()/2f))
                
                val fx = PHYSICS_POS.x + kotlin.math.cos(currentRodAngle) * 1.0f
                val fy = PHYSICS_POS.y + kotlin.math.sin(currentRodAngle) * 1.0f
                val fPosG = Vector3(fx, fy, PHYSICS_POS.z)
                
                if (arrowF.hasComponent<com.meta.spatial.toolkit.Scale>() && arrowF.getComponent<com.meta.spatial.toolkit.Scale>().scale.x > 0) {
                   arrowF.setComponent(Transform(Pose(fPosG, fQ)))
                }
                
                // Torque arrow sits at the pivot, points along Z. Flip if torque is negative.
                val tauQ = if (torque < 0) Quaternion(1f, 0f, 0f, 0f) else Quaternion(0f, 0f, 0f, 1f)
                if (arrowTau.hasComponent<com.meta.spatial.toolkit.Scale>() && arrowTau.getComponent<com.meta.spatial.toolkit.Scale>().scale.x > 0) {
                   arrowTau.setComponent(Transform(Pose(PHYSICS_POS, tauQ)))
                }
                
                delay(16)
            }
        }
    }

    private fun hideAnatomyModels() {
        CoroutineScope(Dispatchers.Main).launch {
            for (entity in layerEntities.values) {
                entity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
            }
        }
    }

    private fun showAnatomyModels() {
        CoroutineScope(Dispatchers.Main).launch {
            for ((layer, entity) in layerEntities) {
                // Only the master anatomy model is shown when returning to Biology
                if (layer == "cc5/human_atanomy.glb") {
                    entity.setComponent(com.meta.spatial.toolkit.Scale(NORMAL_SCALE))
                } else {
                    entity.setComponent(com.meta.spatial.toolkit.Scale(Vector3(0f, 0f, 0f)))
                }
            }
            selectedLayer = null
        }
    }

    private fun startDroneAnimation() {
        droneAnimationJob?.cancel()
        droneAnimationJob = CoroutineScope(Dispatchers.Main).launch {
            var t = 0f
            while (true) {
                val bobY   = 0.08f * sin(t * 2.0f)
                val driftX = 0.15f * sin(t * 0.7f)
                val halfYaw = (t * 30f * Math.PI.toFloat() / 180f) / 2f
                val q = Quaternion(cos(halfYaw), 0f, sin(halfYaw), 0f)
                val pos = Vector3(droneAnchorPos.x + driftX, droneAnchorPos.y + bobY, droneAnchorPos.z)
                droneEntity?.setComponent(Transform(Pose(pos, q)))
                t += 0.016f
                delay(16)
            }
        }
    }

    private fun pushContextToVoiceAgent() {
        val course = activeCourse ?: return
        
        val contextBuilder = StringBuilder()
        contextBuilder.append("Environment: ${if (isVRMode) "Fully Immersive VR Simulation" else "Mixed Reality Passthrough"}. ")
        contextBuilder.append("Activity: ${course.title}. ")
        
        when (course.category) {
            "Biology" -> {
                if (!selectedLayer.isNullOrEmpty()) {
                    val partLabel = ALL_BODY_PARTS.find { it.glbLayer == selectedLayer }?.label ?: selectedLayer
                    contextBuilder.append("Student is currently holding and inspecting: the $partLabel. Focus your explanation on this specific anatomical structure.")
                } else {
                    contextBuilder.append("Student is viewing the full 3D human body model. They have not selected a specific organ yet.")
                }
            }
            "Physics" -> {
                val module = activeLessonModule
                if (module != null) {
                    val stepIndex = currentLessonStep
                    if (stepIndex in module.steps.indices) {
                        val step = module.steps[stepIndex]
                        contextBuilder.append("Current lesson step: '${step.title}'. Objective: '${step.caption}'. Formula displayed: '${step.formula}'. ")
                        
                        // If it's the interactive lab step
                        if (module.id == "phy_1" && stepIndex == module.steps.size - 1) {
                            contextBuilder.append("Student is using sliders. Current live values: ")
                            contextBuilder.append("Particle Velocity (v) = $physicsV m/s, ")
                            contextBuilder.append("Magnetic Field (B) = $physicsB Tesla, ")
                            contextBuilder.append("Particle Charge (q) = ${if (physicsQ > 0) "Positive (+1)" else "Negative (-1)"}. ")
                            val force = physicsV * physicsB * physicsQ
                            contextBuilder.append("Resulting simulated force is ${force} N. Explain what happens to the particle trail based on these exact values.")
                        }
                    }
                }
            }
        }
        
        voiceAgentClient.updateContext(course.category, contextBuilder.toString())
    }

    override fun onStart() { super.onStart(); mLifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START) }
    override fun onResume() { super.onResume(); mLifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
    override fun onPause() { super.onPause(); mLifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
    override fun onStop() { super.onStop(); mLifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP) }
    override fun onDestroy() { super.onDestroy(); mLifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY); mViewModelStore.clear(); voiceAgentClient.disconnect(); droneAnimationJob?.cancel() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); mSavedStateRegistryController.performSave(outState) }
}
