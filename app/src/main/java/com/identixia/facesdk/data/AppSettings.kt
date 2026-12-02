package com.identixia.facesdk.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.identixia.facesdk.engine.LivenessPolicy
import com.identixia.facesdk.engine.QualityProfile
import com.identixia.facesdk.engine.VerificationPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Everything the user can change, in one value. */
data class Settings(
    val matchThreshold: Float = VerificationPolicy.DEFAULT.matchThreshold,
    val livenessThreshold: Float = LivenessPolicy.DEFAULT.liveThreshold,
    val requireLiveOnEnroll: Boolean = false,
    val requireLiveOnIdentify: Boolean = true,
    val threadCount: Int = 0,
    val frontCamera: Boolean = true,
    /** Identify on every steady frame rather than waiting for the shutter. */
    val autoIdentify: Boolean = true,
    /** Capture on its own once a well-framed face has been held still. */
    val autoCapture: Boolean = true,

    // Head-pose limits for enrolment, in degrees. An enrolment photo taken at an angle
    // produces a template that matches that angle, so these are the quietest way to make a
    // gallery worse — they belong in front of the user, not buried in a constant.
    val maxYawDegrees: Float = DEFAULT_POSE_LIMIT,
    val maxPitchDegrees: Float = DEFAULT_POSE_LIMIT,
    val maxRollDegrees: Float = DEFAULT_POSE_LIMIT,
    val licenseKey: String = "",
    /** True once a key has been activated on this device, so start-up can skip straight to init. */
    val activated: Boolean = false,
) {
    /** The thresholds handed to every SDK call this app makes. */
    val verification: VerificationPolicy
        get() = VerificationPolicy(matchThreshold = matchThreshold, policyId = "app")

    val liveness: LivenessPolicy
        get() = LivenessPolicy(
            liveThreshold = livenessThreshold,
            policyId = "app",
        )

    /** What counts as a usable enrolment photo, from the sliders in Settings. */
    val enrollment: QualityProfile
        get() = QualityProfile.ENROLLMENT.copy(
            maxYawDegrees = maxYawDegrees,
            maxPitchDegrees = maxPitchDegrees,
            maxRollDegrees = maxRollDegrees,
            profileId = "app-enrollment",
        )

    /** The same limits, relaxed, for judging a probe rather than an enrolment. */
    val verificationProfile: QualityProfile
        get() = QualityProfile.VERIFICATION.copy(
            maxYawDegrees = maxYawDegrees,
            maxPitchDegrees = maxPitchDegrees,
            maxRollDegrees = maxRollDegrees,
            profileId = "app-verification",
        )

    companion object {
        const val DEFAULT_POSE_LIMIT = 20f
        const val MIN_POSE_LIMIT = 5f
        const val MAX_POSE_LIMIT = 60f
    }
}

/**
 * Settings persistence. The kit never reads preferences itself, so this is the single place
 * the app turns a user choice into a policy the kit is handed.
 */
class AppSettings(context: Context) {

    private val store: DataStore<Preferences> = context.applicationContext.dataStore

    val flow: Flow<Settings> = store.data.map { p ->
        Settings(
            matchThreshold = p[MATCH] ?: VerificationPolicy.DEFAULT.matchThreshold,
            livenessThreshold = p[LIVENESS] ?: LivenessPolicy.DEFAULT.liveThreshold,
            requireLiveOnEnroll = p[LIVE_ENROLL] ?: false,
            requireLiveOnIdentify = p[LIVE_IDENTIFY] ?: true,
            threadCount = p[THREADS] ?: 0,
            frontCamera = p[FRONT_CAMERA] ?: true,
            autoIdentify = p[AUTO_IDENTIFY] ?: true,
            autoCapture = p[AUTO_CAPTURE] ?: true,
            maxYawDegrees = p[YAW] ?: Settings.DEFAULT_POSE_LIMIT,
            maxPitchDegrees = p[PITCH] ?: Settings.DEFAULT_POSE_LIMIT,
            maxRollDegrees = p[ROLL] ?: Settings.DEFAULT_POSE_LIMIT,
            licenseKey = p[LICENSE] ?: "",
            activated = p[ACTIVATED] ?: false,
        )
    }

    suspend fun setMatchThreshold(v: Float) = put(MATCH, v.coerceIn(0.1f, 0.99f))
    suspend fun setLivenessThreshold(v: Float) = put(LIVENESS, v.coerceIn(0.05f, 0.99f))
    suspend fun setRequireLiveOnEnroll(v: Boolean) = put(LIVE_ENROLL, v)
    suspend fun setRequireLiveOnIdentify(v: Boolean) = put(LIVE_IDENTIFY, v)
    suspend fun setThreadCount(v: Int) = put(THREADS, v.coerceIn(0, 16))
    suspend fun setFrontCamera(v: Boolean) = put(FRONT_CAMERA, v)
    suspend fun setAutoIdentify(v: Boolean) = put(AUTO_IDENTIFY, v)
    suspend fun setAutoCapture(v: Boolean) = put(AUTO_CAPTURE, v)
    suspend fun setMaxYaw(v: Float) = put(YAW, clampPose(v))
    suspend fun setMaxPitch(v: Float) = put(PITCH, clampPose(v))
    suspend fun setMaxRoll(v: Float) = put(ROLL, clampPose(v))

    suspend fun setLicense(key: String, activated: Boolean) {
        store.edit {
            it[LICENSE] = key
            it[ACTIVATED] = activated
        }
    }

    /** Restores every threshold and toggle; the license is deliberately left alone. */
    suspend fun resetToDefaults() {
        val defaults = Settings()
        store.edit {
            it[MATCH] = defaults.matchThreshold
            it[LIVENESS] = defaults.livenessThreshold
            it[LIVE_ENROLL] = defaults.requireLiveOnEnroll
            it[LIVE_IDENTIFY] = defaults.requireLiveOnIdentify
            it[THREADS] = defaults.threadCount
            it[FRONT_CAMERA] = defaults.frontCamera
            it[AUTO_IDENTIFY] = defaults.autoIdentify
            it[AUTO_CAPTURE] = defaults.autoCapture
            it[YAW] = defaults.maxYawDegrees
            it[PITCH] = defaults.maxPitchDegrees
            it[ROLL] = defaults.maxRollDegrees
        }
    }

    private fun clampPose(v: Float) =
        v.coerceIn(Settings.MIN_POSE_LIMIT, Settings.MAX_POSE_LIMIT)

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }

    private companion object {
        val MATCH = floatPreferencesKey("match_threshold")
        val LIVENESS = floatPreferencesKey("liveness_threshold")
        val LIVE_ENROLL = booleanPreferencesKey("live_on_enroll")
        val LIVE_IDENTIFY = booleanPreferencesKey("live_on_identify")
        val THREADS = intPreferencesKey("thread_count")
        val FRONT_CAMERA = booleanPreferencesKey("front_camera")
        val AUTO_IDENTIFY = booleanPreferencesKey("auto_identify")
        val AUTO_CAPTURE = booleanPreferencesKey("auto_capture")
        val YAW = floatPreferencesKey("max_yaw")
        val PITCH = floatPreferencesKey("max_pitch")
        val ROLL = floatPreferencesKey("max_roll")
        val LICENSE = stringPreferencesKey("license_key")
        val ACTIVATED = booleanPreferencesKey("license_activated")
    }
}

private val Context.dataStore by preferencesDataStore(name = "identixia_settings")
