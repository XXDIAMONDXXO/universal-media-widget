package com.umw

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import com.umw.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = MediaWidgetProvider.isNotificationAccessGranted(this)
        binding.tvStatus.text = if (granted) {
            getString(R.string.status_granted)
        } else {
            getString(R.string.status_not_granted)
        }
        binding.btnPermission.text = if (granted) {
            getString(R.string.btn_review_permission)
        } else {
            getString(R.string.btn_grant_permission)
        }
        // Trigger widget refresh whenever the user opens the app
        MediaWidgetProvider.requestUpdate(this)
    }
}
