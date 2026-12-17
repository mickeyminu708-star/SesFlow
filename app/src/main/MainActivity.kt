package com.sesflow.app

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView
import androidx.activity.ComponentActivity

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this).apply {
            text = "SesFlow • Creater DLS\nApp safely open ho gaya!"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0F121C"))
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        setContentView(tv)
    }
}
