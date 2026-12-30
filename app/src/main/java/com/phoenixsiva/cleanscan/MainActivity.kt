package com.phoenixsiva.cleanscan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.phoenixsiva.cleanscan.data.local.CleanScanDatabase
import com.phoenixsiva.cleanscan.ui.home.HomeRoute
import com.phoenixsiva.cleanscan.ui.home.HomeViewModel
import com.phoenixsiva.cleanscan.ui.theme.CleanScanTheme

class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels {
        HomeViewModel.factory(CleanScanDatabase.getInstance(applicationContext).documentDao())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CleanScanTheme {
                HomeRoute(viewModel = homeViewModel)
            }
        }
    }
}
