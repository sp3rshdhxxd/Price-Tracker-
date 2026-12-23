package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.PriceTrackerDatabase
import com.example.data.remote.GeminiPriceExtractor
import com.example.data.remote.HiddenWebViewFetcher
import com.example.data.repository.PriceTrackerRepository
import com.example.firebase.configureAppCheck
import com.example.ui.screens.PriceTrackerScreen
import com.example.ui.theme.PriceTrackerTheme
import com.example.ui.viewmodel.PriceTrackerViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: PriceTrackerViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val database = PriceTrackerDatabase.getInstance(applicationContext)
        val repository = PriceTrackerRepository(
            dao = database.trackedProductDao(),
            categoryDao = database.categoryDao(),
            database = database,
            webViewFetcher = HiddenWebViewFetcher(applicationContext),
            priceExtractor = GeminiPriceExtractor(),
        )
        viewModel = ViewModelProvider(
            this,
            PriceTrackerViewModel.Factory(repository),
        )[PriceTrackerViewModel::class.java]

        // Only ingest ACTION_SEND on fresh launch (avoid re-triggering on configuration changes).
        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            PriceTrackerTheme {
                PriceTrackerScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.handleSharedText(sharedText)
            }
        }
    }
}
