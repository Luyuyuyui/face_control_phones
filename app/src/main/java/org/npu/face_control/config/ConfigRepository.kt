package org.npu.face_control.config

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONObject
import org.npu.face_control.FaceAnalyzer.FaceAction
import kotlin.math.roundToInt

/**
 * 进程级配置仓库：Activity 与两个 Service 同进程共享。
 *
 * 设计：持久化用 SharedPreferences + org.json（零新增依赖）；对外暴露 @Volatile 快照，
 * 消费端（FaceAnalyzer 每帧、服务每动作）直接读快照即可热生效，无需通知机制。
 */
object ConfigRepository {
    private const val TAG = "ConfigRepository"
    private const val PREFS_NAME = "face_control_settings"
    private const val KEY_JSON = "app_config_json"

    /** 用户在设置页编辑并保存的原始配置 */
    @Volatile private var storedConfig: AppConfig = AppConfig.DEFAULT

    /** 实际生效配置（自定义模式关闭时回落内置默认） */
    @Volatile private var effectiveConfig: AppConfig = AppConfig.DEFAULT

    /** 运行时阈值快照，供 FaceAnalyzer 每帧读取 */
    @Volatile var tuning: RuntimeTuning = RuntimeTuning.DEFAULT
        private set

    @Volatile private var prefs: SharedPreferences? = null

    /** 幂等初始化；MainActivity.onCreate 与 FaceControlForegroundService.onCreate 都调用。 */
    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val persisted = p.getString(KEY_JSON, null)
            val loaded = runCatching {
                if (persisted != null) parse(persisted)
                else {
                    val teamValues = context.getSharedPreferences("face_control_config", Context.MODE_PRIVATE).all
                    if (teamValues.isEmpty()) AppConfig.DEFAULT
                    else AppConfig.DEFAULT.copy(
                        sensitivity = decodeSensitivity(JSONObject(teamValues)),
                        customSensitivityEnabled = true
                    )
                }
            }
                .getOrElse {
                    Log.e(TAG, "配置解析失败，使用默认值", it)
                    AppConfig.DEFAULT
                }
            if (persisted == null && loaded.customSensitivityEnabled) {
                p.edit().putString(KEY_JSON, encode(loaded).toString()).apply()
            }
            storedConfig = loaded
            prefs = p
            recompute()
            Log.i(TAG, "配置已加载: customMode=${loaded.customModeEnabled}")
        }
    }

    /** 设置页编辑用的原始配置 */
    fun stored(): AppConfig = storedConfig

    /** 运行时实际生效的配置 */
    fun effective(): AppConfig = effectiveConfig

    fun save(config: AppConfig) {
        storedConfig = config
        recompute()
        prefs?.edit()?.putString(KEY_JSON, encode(config).toString())?.apply()
    }

    fun resetToDefault() {
        storedConfig = AppConfig.DEFAULT
        recompute()
        prefs?.edit()?.putString(KEY_JSON, encode(storedConfig).toString())?.apply()
    }

    private fun recompute() {
        val c = storedConfig
        effectiveConfig = c.effective()
        tuning = effectiveConfig.sensitivity
    }

    // ------------------------- JSON 编解码（org.json 随平台提供） -------------------------

    private fun encode(c: AppConfig): JSONObject = JSONObject().apply {
        put("customModeEnabled", c.customModeEnabled)
        put("customSensitivityEnabled", c.customSensitivityEnabled)
        put("compoundGesturesEnabled", c.compoundGesturesEnabled)
        put("horizontalCompound", c.horizontalCompound.name)
        put("verticalCompound", c.verticalCompound.name)
        val t = c.sensitivity
        put("sensitivity", JSONObject().apply {
            put("blinkEarThreshold", t.blinkEarThreshold.toDouble())
            put("shakeLeftRatio", t.shakeLeftRatio.toDouble())
            put("shakeRightRatio", t.shakeRightRatio.toDouble())
            put("nodRatio", t.nodRatio.toDouble())
            put("lookUpRatio", t.lookUpRatio.toDouble())
            put("mouthOpenMar", t.mouthOpenMar.toDouble())
            put("crosshairStepPx", t.crosshairStepPx.toDouble())
            put("crosshairShakeLeftRatio", t.crosshairShakeLeftRatio.toDouble())
            put("crosshairShakeRightRatio", t.crosshairShakeRightRatio.toDouble())
            put("crosshairNodRatio", t.crosshairNodRatio.toDouble())
            put("crosshairLookUpRatio", t.crosshairLookUpRatio.toDouble())
            put("longBlinkMinMs", t.longBlinkMinMs)
            put("doubleBlinkMinIntervalMs", t.doubleBlinkMinIntervalMs)
            put("doubleBlinkMaxIntervalMs", t.doubleBlinkMaxIntervalMs)
            put("sequenceConfirmMs", t.sequenceConfirmMs)
        })
        put("portrait", encodeMap(c.portraitMap))
        put("landscape", encodeMap(c.landscapeMap))
        put("crosshair", encodeMap(c.crosshairMap))
    }

    private fun encodeMap(m: Map<FaceAction, GestureBehavior>): JSONObject =
        JSONObject().apply { m.forEach { (a, b) -> put(a.name, b.name) } }

    private fun parse(raw: String?): AppConfig {
        if (raw.isNullOrBlank()) return AppConfig.DEFAULT
        val root = JSONObject(raw)
        val d = AppConfig.DEFAULT
        return AppConfig(
            customModeEnabled = root.optBoolean("customModeEnabled", false),
            customSensitivityEnabled = root.optBoolean(
                "customSensitivityEnabled", root.optBoolean("customModeEnabled", false)
            ),
            compoundGesturesEnabled = root.optBoolean("compoundGesturesEnabled", d.compoundGesturesEnabled),
            horizontalCompound = decodeCompound(root, "horizontalCompound", d.horizontalCompound),
            verticalCompound = decodeCompound(root, "verticalCompound", d.verticalCompound),
            sensitivity = decodeSensitivity(root.optJSONObject("sensitivity")),
            portraitMap = decodeMap(root.optJSONObject("portrait"), d.portraitMap),
            landscapeMap = decodeMap(root.optJSONObject("landscape"), d.landscapeMap),
            crosshairMap = decodeMap(root.optJSONObject("crosshair"), d.crosshairMap)
        )
    }

    private fun decodeCompound(json: JSONObject, key: String, fallback: GestureBehavior): GestureBehavior =
        GestureBehavior.COMPOUND_OPTIONS.firstOrNull { it.name == json.optString(key) } ?: fallback

    private fun decodeSensitivity(json: JSONObject?): RuntimeTuning {
        val d = RuntimeTuning.DEFAULT
        if (json == null) return d

        fun read(key: String, fallback: Float): Float =
            json.optDouble(key, fallback.toDouble()).toFloat().takeIf { it.isFinite() } ?: fallback
        fun oldThreshold(key: String, fallback: Float, convert: (Float) -> Float): Float {
            if (!json.has(key)) return fallback
            return (convert(read(key, .50f)) * 100f).roundToInt() / 100f
        }
        return RuntimeTuning(
            blinkEarThreshold = read("blinkEarThreshold", RuntimeTuning.REFERENCE_EAR *
                oldThreshold("earCloseSensitivity", d.blinkEarThreshold / RuntimeTuning.REFERENCE_EAR) {
                    .30f + .40f * it
                }),
            longBlinkMinMs = json.optLong("longBlinkMinMs", json.optLong("longBlinkMs", d.longBlinkMinMs)),
            doubleBlinkMinIntervalMs = json.optLong(
                "doubleBlinkMinIntervalMs", json.optLong("doubleBlinkMinInterval", d.doubleBlinkMinIntervalMs)
            ),
            doubleBlinkMaxIntervalMs = json.optLong(
                "doubleBlinkMaxIntervalMs", json.optLong(
                    "doubleBlinkMaxInterval", json.optLong("doubleBlinkWindowMs", d.doubleBlinkMaxIntervalMs)
                )
            ),
            shakeLeftRatio = read("shakeLeftRatio", oldThreshold("shakeSensitivity", d.shakeLeftRatio) {
                .5f + .25f * (1.5f - it)
            }),
            shakeRightRatio = read("shakeRightRatio", oldThreshold("shakeSensitivity", d.shakeRightRatio) {
                .5f - .25f * (1.5f - it)
            }),
            nodRatio = read("nodRatio", oldThreshold("nodSensitivity", d.nodRatio) { .70f - .20f * it }),
            lookUpRatio = read("lookUpRatio", oldThreshold("nodSensitivity", d.lookUpRatio) { .25f + .20f * it }),
            mouthOpenMar = read("mouthOpenMar", d.mouthOpenMar),
            crosshairStepPx = read("crosshairStepPx", read("crosshairSpeedPx", d.crosshairStepPx)),
            crosshairShakeLeftRatio = read(
                "crosshairShakeLeftRatio", oldThreshold("crosshairShakeSensitivity", d.crosshairShakeLeftRatio) {
                    .5f + .10f * (1.5f - it)
                }
            ),
            crosshairShakeRightRatio = read(
                "crosshairShakeRightRatio", oldThreshold("crosshairShakeSensitivity", d.crosshairShakeRightRatio) {
                    .5f - .10f * (1.5f - it)
                }
            ),
            crosshairNodRatio = read("crosshairNodRatio", oldThreshold("crosshairNodSensitivity", d.crosshairNodRatio) {
                .5f + .05f * (1.5f - it)
            }),
            crosshairLookUpRatio = read(
                "crosshairLookUpRatio", oldThreshold("crosshairNodSensitivity", d.crosshairLookUpRatio) {
                    .5f - .05f * (1.5f - it)
                }
            ),
            sequenceConfirmMs = json.optLong("sequenceConfirmMs", json.optLong("shakeConfirmDelayMs", d.sequenceConfirmMs))
        ).let { t ->
            t.copy(
                shakeLeftRatio = t.shakeLeftRatio.coerceIn(0.51f, 1f),
                shakeRightRatio = t.shakeRightRatio.coerceIn(0f, 0.49f),
                nodRatio = t.nodRatio.coerceIn(0.51f, 1f),
                lookUpRatio = t.lookUpRatio.coerceIn(0f, 0.49f),
                crosshairShakeLeftRatio = t.crosshairShakeLeftRatio.coerceIn(0.51f, 1f),
                crosshairShakeRightRatio = t.crosshairShakeRightRatio.coerceIn(0f, 0.49f),
                crosshairNodRatio = t.crosshairNodRatio.coerceIn(0.51f, 1f),
                crosshairLookUpRatio = t.crosshairLookUpRatio.coerceIn(0f, 0.49f)
            )
        }
    }

    private fun decodeMap(o: JSONObject?, fallback: Map<FaceAction, GestureBehavior>): Map<FaceAction, GestureBehavior> {
        if (o == null) return fallback
        return FaceAction.entries.associateWith { action ->
            val name = o.optString(action.name, "")
            runCatching { GestureBehavior.valueOf(name) }
                .getOrDefault(fallback[action] ?: GestureBehavior.NONE)
        }
    }
}
