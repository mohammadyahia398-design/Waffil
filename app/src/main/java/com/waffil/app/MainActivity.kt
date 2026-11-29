package com.waffil.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.waffil.app.presentation.navigation.WaffilNavigation

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as WaffilApplication).container
        setContent {
            MaterialTheme {
                Surface {
                    WaffilNavigation(container = container)
                }
            }
        }
    }
}
