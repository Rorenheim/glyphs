package com.glyphs.phone3glyph

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.glyphs.phone3glyph.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.openGlyphToysManager.setOnClickListener {
            val intent = Intent().setComponent(
                ComponentName(
                    "com.nothing.thirdparty",
                    "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity",
                ),
            )
            try {
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(this, R.string.toys_manager_unavailable, Toast.LENGTH_LONG).show()
            }
        }
    }
}
