
package com.screencast.app

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class PhotosActivity : ComponentActivity() {

    private lateinit var imageView: ImageView
    private lateinit var statusText: TextView

    private val selectPhoto =
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->

            if (uri != null) {
                showPhoto(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
        }

        val title = TextView(this).apply {
            text = "ScreenCast Photos"
            textSize = 26f
            gravity = Gravity.CENTER
        }

        statusText = TextView(this).apply {
            text = "Seleccioná una fotografía"
            textSize = 16f
            gravity = Gravity.CENTER
        }

        imageView = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        val openButton = Button(this).apply {
            text = "ABRIR FOTOGRAFÍA"
            setOnClickListener {
                selectPhoto.launch("image/*")
            }
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(openButton)

        layout.addView(
            imageView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(layout)
    }

    private fun showPhoto(uri: Uri) {
        try {
            imageView.setImageURI(uri)
            statusText.text = "Fotografía cargada"
        } catch (e: Exception) {
            statusText.text = "No se pudo abrir la fotografía"
        }
    }

    override fun onDestroy() {
        imageView.setImageDrawable(null)
        super.onDestroy()
    }
}
