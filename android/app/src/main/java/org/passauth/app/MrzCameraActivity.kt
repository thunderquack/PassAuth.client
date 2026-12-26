package org.passauth.app

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Paint
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.camera.core.CameraSelector
import androidx.camera.core.Camera
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.io.File

class MrzCameraActivity : Activity(), LifecycleOwner {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }
    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var provider: ProcessCameraProvider? = null
    private var button: TextView? = null
    private var flashButton: ImageButton? = null
    private var message: TextView? = null
    private var flashEnabled = false
    private fun dp(v:Int) = (v*resources.displayMetrics.density+0.5f).toInt()
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        window.statusBarColor=Color.rgb(16,43,82)
        window.navigationBarColor=Color.BLACK
        lifecycleRegistry.currentState=Lifecycle.State.CREATED
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(16,43,82))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view,insets ->
            val safe=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left,safe.top,safe.right,safe.bottom)
            insets
        }
        root.addView(TextView(this).apply {
            setText(R.string.camera_mrz_title)
            textSize=19f
            setTextColor(Color.WHITE)
            setTypeface(null,Typeface.BOLD)
            gravity=Gravity.CENTER
            setPadding(dp(18),dp(24),dp(18),dp(22))
        })
        val frame=FrameLayout(this)
        val preview=PreviewView(this).apply { scaleType=PreviewView.ScaleType.FILL_CENTER }
        frame.addView(preview,FrameLayout.LayoutParams(-1,-1))
        frame.addView(MrzGuideView(this),FrameLayout.LayoutParams(-1,-1))
        flashButton=ImageButton(this).apply {
            setImageResource(R.drawable.ic_flashlight)
            imageTintList=ColorStateList.valueOf(Color.WHITE)
            contentDescription=getString(R.string.camera_flash_on)
            background=GradientDrawable().apply {
                shape=GradientDrawable.OVAL
                setColor(Color.argb(155,28,66,108))
                setStroke(dp(1),Color.argb(175,145,177,210))
            }
            scaleType=android.widget.ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(15),dp(15),dp(15),dp(15))
            isClickable=true
            isFocusable=true
            visibility=View.GONE
            setOnClickListener { toggleFlash() }
        }
        frame.addView(flashButton,FrameLayout.LayoutParams(dp(56),dp(56),Gravity.START or Gravity.BOTTOM).apply {
            marginStart=dp(16)
            bottomMargin=dp(16)
        })
        root.addView(frame,LinearLayout.LayoutParams(-1,0,1f))
        val footer=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER
            setPadding(dp(20),dp(15),dp(20),dp(22))
        }
        message=TextView(this).apply {
            setText(R.string.camera_mrz_hint)
            textSize=14f
            gravity=Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        footer.addView(message)
        button=TextView(this).apply {
            setText(R.string.camera_capture)
            textSize=17f
            gravity=Gravity.CENTER
            setTypeface(null,Typeface.BOLD)
            setTextColor(Color.WHITE)
            background=GradientDrawable().apply {
                setColor(Color.rgb(20,100,172))
                cornerRadius=dp(14).toFloat()
            }
            isClickable=true
            isFocusable=true
            setOnClickListener { takePhoto() }
        }
        footer.addView(button,LinearLayout.LayoutParams(-1,dp(56)).apply { topMargin=dp(15) })
        root.addView(footer)
        setContentView(root)
        ViewCompat.requestApplyInsets(root)
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                if (!isFinishing && !isDestroyed) {
                    provider=future.get()
                    val cameraPreview=Preview.Builder().build()
                    cameraPreview.surfaceProvider=preview.surfaceProvider
                    capture=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
                    provider!!.unbindAll()
                    camera=provider!!.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,cameraPreview,capture)
                    flashButton?.visibility=if (camera?.cameraInfo?.hasFlashUnit() == true) View.VISIBLE else View.GONE
                }
            } catch (e:Exception) {
                message?.setText(R.string.camera_open_error)
                button?.isEnabled=false
            }
        },ContextCompat.getMainExecutor(this))
    }
    private fun toggleFlash() {
        val activeCamera=camera ?: return
        if (!activeCamera.cameraInfo.hasFlashUnit()) return
        flashEnabled=!flashEnabled
        activeCamera.cameraControl.enableTorch(flashEnabled)
        flashButton?.contentDescription=getString(if (flashEnabled) R.string.camera_flash_off else R.string.camera_flash_on)
    }
    private fun takePhoto() {
        val camera=capture ?: return
        button?.isEnabled=false
        flashButton?.isEnabled=false
        button?.setText(R.string.camera_capturing)
        val file=File(cacheDir,"passport-capture.jpg")
        camera.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),ContextCompat.getMainExecutor(this),
            object:ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output:ImageCapture.OutputFileResults) {
                    setResult(RESULT_OK)
                    finish()
                }
                override fun onError(exception:androidx.camera.core.ImageCaptureException) {
                    message?.setText(R.string.camera_capture_error)
                    button?.isEnabled=true
                    button?.setText(R.string.camera_retry)
                    flashButton?.isEnabled=true
                }
            })
    }
    override fun onStart() { super.onStart();lifecycleRegistry.currentState=Lifecycle.State.STARTED }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ViewCompat.requestApplyInsets(window.decorView)
    }
    override fun onResume() { super.onResume();lifecycleRegistry.currentState=Lifecycle.State.RESUMED }
    override fun onPause() {
        if (flashEnabled) {
            flashEnabled=false
            camera?.cameraControl?.enableTorch(false)
            flashButton?.contentDescription=getString(R.string.camera_flash_on)
        }
        lifecycleRegistry.currentState=Lifecycle.State.STARTED
        super.onPause()
    }
    override fun onStop() { lifecycleRegistry.currentState=Lifecycle.State.CREATED;super.onStop() }
    override fun onDestroy() { provider?.unbindAll();lifecycleRegistry.currentState=Lifecycle.State.DESTROYED;super.onDestroy() }
}

private class MrzGuideView(context:android.content.Context):View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas:Canvas) {
        val d=resources.displayMetrics.density
        val left=20*d
        val right=width-20*d
        val top=height*0.52f
        val bottom=top+105*d
        paint.color=Color.argb(75,0,0,0)
        paint.style=Paint.Style.FILL
        canvas.drawRect(0f,0f,width.toFloat(),top,paint)
        canvas.drawRect(0f,bottom,width.toFloat(),height.toFloat(),paint)
        paint.color=Color.rgb(69,200,237)
        paint.strokeWidth=4*d
        paint.style=Paint.Style.STROKE
        val edge=22*d
        val path=Path().apply {
            moveTo(left,top+edge);lineTo(left,top);lineTo(left+edge,top)
            moveTo(right-edge,top);lineTo(right,top);lineTo(right,top+edge)
            moveTo(left,bottom-edge);lineTo(left,bottom);lineTo(left+edge,bottom)
            moveTo(right-edge,bottom);lineTo(right,bottom);lineTo(right,bottom-edge)
        }
        canvas.drawPath(path,paint)
    }
}
