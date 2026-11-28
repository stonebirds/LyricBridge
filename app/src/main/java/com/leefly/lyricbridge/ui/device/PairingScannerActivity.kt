package com.leefly.lyricbridge.ui.device

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cn.mtjsoft.barcodescanning.ScanningManager
import cn.mtjsoft.barcodescanning.config.Config
import cn.mtjsoft.barcodescanning.config.ScanType
import cn.mtjsoft.barcodescanning.interfaces.AlbumOnClickListener
import cn.mtjsoft.barcodescanning.interfaces.CallBackFileUri
import cn.mtjsoft.barcodescanning.interfaces.ScanResultListener
import java.lang.ref.WeakReference

/** Presents the upstream scanner and returns one result to the device screen. */
internal class PairingScannerActivity : ComponentActivity() {
    private var opened = false
    private var leftForScanner = false

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openScanner() else finishWithError("需要相机权限才能扫码")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
        } else if (!packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA)) {
            finishWithError("这台手机无后置相机，可使用手动 IP")
        } else if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            openScanner()
        } else {
            permission.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onPause() {
        super.onPause()
        if (opened) leftForScanner = true
    }

    override fun onResume() {
        super.onResume()
        if (leftForScanner) finish()
    }

    private fun openScanner() {
        if (opened || isFinishing) return
        opened = true
        ScanningManager.instance.openScanningActivity(
            this,
            Config(
                enabled = false,
                scanType = ScanType.QR_CODE,
                albumOnClickListener = ScanAlbum,
                scanResultListener = ScanResult(this),
            ),
        )
    }

    private fun finishWithError(error: String) {
        setResult(RESULT_CANCELED, Intent().putExtra(ERROR, error))
        finish()
    }

    private class ScanResult(activity: PairingScannerActivity) : ScanResultListener {
        private val owner = WeakReference(activity)

        override fun onSuccessListener(value: String?) {
            val activity = owner.get()?.takeUnless { it.isFinishing } ?: return
            if (value.isNullOrBlank()) {
                activity.finishWithError("未读到配对二维码")
            } else {
                activity.setResult(RESULT_OK, Intent().putExtra(CONTENT, value))
                activity.finish()
            }
        }

        override fun onFailureListener(error: String) = Unit

        override fun onCompleteListener(value: String?) = Unit
    }

    private object ScanAlbum : AlbumOnClickListener {
        private var selecting = false

        override fun onClick(v: View, callBack: CallBackFileUri) {
            val activity = v.context.componentActivity() ?: return
            if (selecting) return
            selecting = true
            val registry = activity.activityResultRegistry
            lateinit var cleanup: () -> Unit
            val key = "lyricbridge.scan.ALBUM.${SystemClock.elapsedRealtimeNanos()}"
            val launcher = registry.register(key, ActivityResultContracts.GetContent()) { uri ->
                cleanup()
                if (uri != null && !activity.isDestroyed) callBack.callBackUri(uri)
            }
            val observer = object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) = cleanup()
            }
            cleanup = {
                selecting = false
                launcher.unregister()
                activity.lifecycle.removeObserver(observer)
            }
            activity.lifecycle.addObserver(observer)
            try {
                launcher.launch("image/*")
            } catch (_: ActivityNotFoundException) {
                cleanup()
                android.widget.Toast.makeText(activity, "无法打开相册", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        private fun Context.componentActivity(): ComponentActivity? = when (this) {
            is ComponentActivity -> this
            is ContextWrapper -> baseContext.componentActivity()
            else -> null
        }
    }

    companion object {
        const val CONTENT = "lyricbridge.scan.CONTENT"
        const val ERROR = "lyricbridge.scan.ERROR"
    }
}
