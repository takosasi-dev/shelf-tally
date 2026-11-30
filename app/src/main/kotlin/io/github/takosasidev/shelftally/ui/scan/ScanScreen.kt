@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.takosasidev.shelftally.ui.scan

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.takosasidev.shelftally.core.barcode.BarcodeDecoder
import io.github.takosasidev.shelftally.core.barcode.Luma
import io.github.takosasidev.shelftally.core.calc.Format
import io.github.takosasidev.shelftally.ui.ShelfViewModel
import io.github.takosasidev.shelftally.ui.components.DialogPickRow
import io.github.takosasidev.shelftally.ui.components.EmptyState
import io.github.takosasidev.shelftally.ui.components.groupShape
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

/** この時間だけ読めなければ「手入力で登録」を出す(汚れたバーコードで止まらないように)。 */
private const val SLOW_MS = 8_000L

/**
 * FR-06: バーコードを読む。読めた番号で登録済みの品目を探し、
 * 1 件ならその品目の画面へ、無ければ番号を引き継いだ新規登録へ、複数あれば選ばせる。
 * 画像は端末の中だけで処理する(CameraX の解析の画像 → :core の BarcodeDecoder)。外へは何も送らない。
 */
@Composable
fun ScanScreen(vm: ShelfViewModel, onBack: () -> Unit, onFound: (Long) -> Unit, onNew: (String) -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val items by vm.items.collectAsStateWithLifecycle()

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    /** 読めた番号。入っている間は次の読み取りを受けない。 */
    var code by remember { mutableStateOf<String?>(null) }
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(granted) {
        if (granted) {
            delay(SLOW_MS)
            slow = true
        }
    }

    val matches = code?.let { value -> items.filter { it.barcodeValue == value } }.orEmpty()
    val currentMatches by rememberUpdatedState(matches)
    LaunchedEffect(code) {
        val value = code ?: return@LaunchedEffect
        // 「読めた」をはっきり返す
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when (currentMatches.size) {
            0 -> onNew(value)
            1 -> onFound(currentMatches.first().id)
            else -> Unit // 下の選ぶ画面に任せる
        }
    }

    ScanLayout(granted = granted, slow = slow, onBack = onBack, onManual = { onNew("") }) { modifier ->
        CameraPreview(onDecoded = { if (code == null) code = it }, modifier = modifier)
    }

    // 同じ番号の品目が複数ある(同じ商品を別の名前で登録した)ときは選ばせる
    if (matches.size > 1) {
        AlertDialog(
            onDismissRequest = { code = null },
            title = { Text("どの品目ですか") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    matches.forEachIndexed { index, item ->
                        DialogPickRow(
                            title = item.name,
                            note = "残り ${Format.quantity(item.currentQuantity, item.unit)}",
                            shape = groupShape(index, matches.size),
                        ) { onFound(item.id) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { code = null }) { Text("読み直す") } },
        )
    }
}

/**
 * 画面の形。カメラ([camera])と、その上に重ねる物(暗い幕・枠・案内・手入力のボタン)を分けておく。
 * PC の上の画像(Robolectric)ではカメラが動かないので、撮影のテストは [camera] に代わりの面を渡す。
 */
@Composable
internal fun ScanLayout(
    granted: Boolean,
    slow: Boolean,
    onBack: () -> Unit,
    onManual: () -> Unit,
    /** 走査線を動かすか。撮影のテストでは止める(終わらない動きがあると、テストが「落ち着く」のを待ち続ける)。 */
    animateLine: Boolean = true,
    camera: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("バーコードを読む") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る") }
                },
            )
        },
    ) { padding ->
        if (!granted) {
            EmptyState(
                icon = Icons.Filled.QrCodeScanner,
                title = "カメラの許可が要ります",
                body = "バーコードを読むためだけにカメラを使います。画像は端末の中で処理し、保存も送信もしません。",
                modifier = Modifier.padding(padding),
                actionLabel = "手入力で登録",
                onAction = onManual,
            )
        } else {
            Box(Modifier.padding(padding).fillMaxSize().background(Color.Black)) {
                camera(Modifier.fillMaxSize())
                if (animateLine) {
                    val transition = rememberInfiniteTransition(label = "scan")
                    val position by transition.animateFloat(
                        initialValue = 0.1f,
                        targetValue = 0.9f,
                        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
                        label = "scanLine",
                    )
                    // 位置は描くときに読む(動くたびに組み直さず、描き直しだけにする)
                    ScanFrame({ position }, Modifier.fillMaxSize())
                } else {
                    ScanFrame({ 0.1f }, Modifier.fillMaxSize())
                }
                // カメラの絵の上でも読めるよう、案内は暗い丸い地に載せる
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
                ) {
                    Text(
                        "バーコードを枠に合わせてください",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
                if (slow) {
                    Button(
                        onClick = onManual,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp).heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Filled.Keyboard, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Text("手入力で登録", Modifier.padding(start = ButtonDefaults.IconSpacing))
                    }
                }
            }
        }
    }
}

/**
 * 読み取りの枠。枠の外を暗くして合わせる場所を目立たせ、四隅の鉤と上下に動く線を描く。
 * 枠は画面の中央に、幅の 8 割・横長(1.6:1)で置く。
 */
@Composable
private fun ScanFrame(position: () -> Float, modifier: Modifier = Modifier) {
    // カメラの絵は暗いことが多いので、線はテーマの色を白へ寄せて見えやすくする
    val lineColor = lerp(MaterialTheme.colorScheme.primary, Color.White, 0.4f)
    Canvas(modifier) {
        val w = size.width * 0.8f
        val h = w / 1.6f
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2
        val radius = 20.dp.toPx()
        val hole = RoundRect(left, top, left + w, top + h, CornerRadius(radius))
        drawPath(
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addRoundRect(hole)
            },
            Color.Black.copy(alpha = 0.5f),
        )
        // 枠の全体は細く淡く、四隅だけ太く描く
        drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(left, top), DrawSize(w, h), CornerRadius(radius), style = Stroke(1.dp.toPx()))
        val arm = 32.dp.toPx()
        val corner = Path().apply {
            moveTo(left, top + arm)
            lineTo(left, top + radius)
            arcTo(Rect(left, top, left + 2 * radius, top + 2 * radius), 180f, 90f, false)
            lineTo(left + arm, top)
        }
        val bracket = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        // 左上の鉤を、中心を軸に裏返して 4 隅に置く
        for ((sx, sy) in listOf(1f to 1f, -1f to 1f, 1f to -1f, -1f to -1f)) {
            scale(sx, sy, pivot = center) { drawPath(corner, Color.White, style = bracket) }
        }
        val y = top + h * position()
        drawLine(lineColor, Offset(left + radius, y), Offset(left + w - radius, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

/**
 * カメラのプレビューと解析。書き方は DeskSlate の probe と同じ(1280x720 に近い解像度、YUV、最新の 1 枚だけ)。
 * 解析は Y 面(planes[0])だけを使う。
 */
@Composable
private fun CameraPreview(onDecoded: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnDecoded by rememberUpdatedState(onDecoded)
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val decoder = BarcodeDecoder()
        var provider: ProcessCameraProvider? = null
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            // カメラを開けない端末でも落とさない(手入力の道が残る)
            runCatching {
                val p = future.get()
                provider = p
                p.unbindAll()
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image ->
                    // 解析のスレッドで呼ばれる。必ず close する(閉じないと次の画像が来ない)
                    try {
                        val plane = image.planes[0]
                        val y = Luma.packY(plane.buffer, image.width, image.height, plane.rowStride)
                        val text = decoder.decode(y, image.width, image.height)
                        if (text != null) previewView.post { currentOnDecoded(text) }
                    } catch (e: Exception) {
                        // 1 枚読めなくても次の画像で試す
                    } finally {
                        image.close()
                    }
                }
                p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            provider?.unbindAll()
            executor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}
