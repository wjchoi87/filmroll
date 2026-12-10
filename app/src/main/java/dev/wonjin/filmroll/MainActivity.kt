package dev.wonjin.filmroll

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.wonjin.filmroll.billing.ProManager
import dev.wonjin.filmroll.camera.CameraScreen
import dev.wonjin.filmroll.editor.EditScreen
import dev.wonjin.filmroll.roll.RollDetailScreen
import dev.wonjin.filmroll.roll.RollsScreen
import dev.wonjin.filmroll.ui.ProDialog
import dev.wonjin.filmroll.ui.theme.FilmRollTheme

class MainActivity : ComponentActivity() {

    private lateinit var proManager: ProManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as FilmRollApp
        proManager = ProManager(
            context = this,
            settings = app.container.settings,
            scope = lifecycleScope,
        )

        // 공유 인텐트로 들어온 사진 → 편집 화면 직행
        val sharedImageUri = intent?.data?.takeIf { intent.action == Intent.ACTION_SEND }

        setContent {
            FilmRollTheme {
                Surface(Modifier.fillMaxSize()) {
                    var showPro by remember { mutableStateOf(false) }
                    val navController = rememberNavController()

                    NavHost(navController, startDestination = "camera") {
                        composable("camera") {
                            CameraScreen(
                                onOpenPro = { showPro = true },
                                onOpenGalleryPicker = { navController.navigate("edit") },
                                onOpenRolls = { navController.navigate("rolls") },
                            )
                        }
                        composable("rolls") {
                            RollsScreen(
                                onOpenRoll = { rollId -> navController.navigate("roll/$rollId") },
                                onOpenCamera = {
                                    navController.popBackStack("camera", inclusive = false)
                                },
                            )
                        }
                        composable("roll/{rollId}") { backStack ->
                            val rollId = backStack.arguments
                                ?.getString("rollId")?.toLongOrNull() ?: 0L
                            RollDetailScreen(
                                rollId = rollId,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable("edit?uri={uri}") { backStack ->
                            val uriString = backStack.arguments?.getString("uri")
                            EditScreen(
                                initialUri = sharedImageUri
                                    ?: uriString?.let { android.net.Uri.parse(it) },
                                onBack = { navController.popBackStack() },
                                onOpenPro = { showPro = true },
                            )
                        }
                    }

                    if (showPro) {
                        ProDialog(
                            app = app,
                            onDismiss = { showPro = false },
                            onPurchase = { proManager.launchPurchase(this) },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Billing 재연결 + 구매 복원 (매 포그라운드 — Play 정책상 안전)
        proManager.connect(this)
    }
}