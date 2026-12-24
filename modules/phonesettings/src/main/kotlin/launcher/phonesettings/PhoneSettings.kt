package launcher.phonesettings

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import kotlin.math.roundToInt
import launcher.contracts.Problem
import launcher.contracts.SettingsPage

/** Changes a setting of the phone, or opens Android's page for it where apps may not change it. */
class PhoneSettings(private val context: Context) {

    /** The volume of music, videos and the launcher's voice. */
    fun volume(percent: Int) {
        val audio = context.getSystemService(AudioManager::class.java)
        val most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (most * percent / 100f).roundToInt(), AudioManager.FLAG_SHOW_UI)
    }

    fun brightness(percent: Int) {
        if (!Settings.System.canWrite(context)) throw Problem("The launcher may not change the brightness yet. Allow it in Settings, Phone access.")
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (BRIGHTEST * percent / 100f).roundToInt().coerceAtLeast(DARKEST))
    }

    fun torch(on: Boolean) {
        val cameras = context.getSystemService(CameraManager::class.java)
        val light = cameras.cameraIdList.firstOrNull { cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: throw Problem("This phone has no torch.")
        cameras.setTorchMode(light, on)
    }

    fun open(page: SettingsPage) {
        val intent = Intent(PAGES.getValue(page))
        if (page == SettingsPage.THIS_APP) intent.data = Uri.fromParts("package", context.packageName, null)
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    internal companion object {
        const val BRIGHTEST = 255

        /** Still bright enough to find the way back. */
        const val DARKEST = 5
        val PAGES = mapOf(
            SettingsPage.WIFI to Settings.ACTION_WIFI_SETTINGS,
            SettingsPage.BLUETOOTH to Settings.ACTION_BLUETOOTH_SETTINGS,
            SettingsPage.MOBILE_DATA to Settings.ACTION_DATA_ROAMING_SETTINGS,
            SettingsPage.LOCATION to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
            SettingsPage.FLIGHT_MODE to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            SettingsPage.DISPLAY to Settings.ACTION_DISPLAY_SETTINGS,
            SettingsPage.SOUND to Settings.ACTION_SOUND_SETTINGS,
            SettingsPage.BATTERY to Intent.ACTION_POWER_USAGE_SUMMARY,
            SettingsPage.APPS to Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
            SettingsPage.HOME to Settings.ACTION_HOME_SETTINGS,
            SettingsPage.ASSISTANT to Settings.ACTION_VOICE_INPUT_SETTINGS,
            SettingsPage.THIS_APP to Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            SettingsPage.ALL to Settings.ACTION_SETTINGS,
        )
    }
}
