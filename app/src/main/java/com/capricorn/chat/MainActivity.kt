package com.capricorn.chat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.capricorn.chat.ui.CapricornRoot
import com.capricorn.chat.ui.MainViewModel
import com.capricorn.chat.ui.VmFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel(factory = VmFactory(applicationContext))
            CapricornRoot(vm)
        }
    }
}
