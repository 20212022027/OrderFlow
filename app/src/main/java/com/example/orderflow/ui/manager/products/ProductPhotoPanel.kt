package com.example.orderflow.ui.manager.products
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import com.example.orderflow.ui.navigation.AppDestination
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.Product
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.couriers.prepareCourierPhoto
import com.example.orderflow.ui.manager.operations.ConfirmOperation
import kotlinx.coroutines.*

@Composable
internal fun ProductPhotoPanel(
    product: Product,
    onPhotoUpdated: () -> Unit,
    overview: @Composable () -> Unit
) {
    val context = LocalContext.current
    val repo = (context.applicationContext as OrderFlowApplication).container.productPhotoRepository
    val scope = rememberCoroutineScope()
    val notifyPhotoUpdated by rememberUpdatedState(onPhotoUpdated)
    var photo by remember(product.id) { mutableStateOf<Bitmap?>(null) }
    var busy by remember(product.id) { mutableStateOf(false) }
    var error by remember(product.id) { mutableStateOf<String?>(null) }
    var confirm by remember(product.id) { mutableStateOf(false) }

    suspend fun decode(bytes: ByteArray): Bitmap? = withContext(Dispatchers.Default) {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    suspend fun fetch(preserveSavedPreview: Boolean = false) {
        when (val result = repo.photo(product.id)) {
            is ApiResult.Success -> {
                val bitmap = decode(result.data)
                if (bitmap != null) {
                    photo = bitmap
                } else {
                    if (!preserveSavedPreview) photo = null
                    error = if (preserveSavedPreview) "Photo saved. Server preview unavailable." else "Could not decode photo."
                }
            }
            is ApiResult.Failure -> {
                if (result.statusCode == 404 && !preserveSavedPreview) {
                    photo = null
                } else {
                    error = if (preserveSavedPreview) "Photo saved. Server preview unavailable." else result.message
                }
            }
        }
    }

    fun runPhotoAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Could not complete photo operation."
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && product.isActive) runPhotoAction {
            val bytes = prepareCourierPhoto(context, uri)
            val preview = decode(bytes)
            if (preview == null) {
                error = "Could not decode selected photo."
            } else {
                when (val result = repo.upload(product.id, bytes)) {
                    is ApiResult.Success -> {
                        // Update immediately after server confirmation, not before it.
                        photo = preview
                        notifyPhotoUpdated()
                        // Use the canonical server image when available, retaining the preview if not.
                        fetch(preserveSavedPreview = true)
                    }
                    is ApiResult.Failure -> error = result.message
                }
            }
        }
    }
    LaunchedEffect(product.id) { runPhotoAction { fetch() } }
    OrderFlowCard {
        Surface(
            modifier = Modifier.fillMaxWidth().height(200.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val bitmap = photo
                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        contentDescription = "Product photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            AppDestination.PRODUCTS.icon,
                            contentDescription = null,
                            modifier = Modifier.size(72.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!busy && error == null) {
                            Text("No photo uploaded", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (busy) {
                    LinearProgressIndicator(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    )
                }
            }
        }
        overview()
        error?.let { OrderFlowMessage(it, OrderFlowMessageType.ERROR) }
        if (product.isActive) {
            OrderFlowPrimaryButton(
                if (photo == null) "Add photo" else "Change photo",
                { picker.launch("image/*") },
                enabled = !busy
            )
            if (photo != null) {
                OrderFlowSecondaryButton("Remove photo", { confirm = true }, enabled = !busy)
            }
        }
    }
    if (confirm) ConfirmOperation(
        "Remove product photo?",
        "The catalogue photo will be removed.",
        { confirm = false }
    ) {
        confirm = false
        runPhotoAction {
            when (val result = repo.remove(product.id)) {
                is ApiResult.Success -> {
                    // The server has deleted the photo; no extra GET is needed.
                    photo = null
                    notifyPhotoUpdated()
                }
                is ApiResult.Failure -> error = result.message
            }
        }
    }
}

private val thumbnails = android.util.LruCache<String,Bitmap>(32)
private val photoPermits = kotlinx.coroutines.sync.Semaphore(3)

@Composable internal fun ProductThumbnail(product:Product) {
    val context=LocalContext.current
    val repo=(context.applicationContext as OrderFlowApplication).container.productPhotoRepository
    val cacheKey=product.photoUpdatedAt?.let{"${product.id}:$it"}
    var photo by remember(cacheKey){mutableStateOf(cacheKey?.let{thumbnails.get(it)})}
    LaunchedEffect(cacheKey){
        if(cacheKey!=null&&photo==null){
            photoPermits.acquire()
            try{
                val cached=thumbnails.get(cacheKey)
                if(cached!=null)photo=cached
                else when(val result=repo.photo(product.id)){
                    is ApiResult.Success->{val bitmap=withContext(Dispatchers.Default){BitmapFactory.decodeByteArray(result.data,0,result.data.size)};if(bitmap!=null){thumbnails.put(cacheKey,bitmap);photo=bitmap}}
                    is ApiResult.Failure->Unit
                }
            }finally{photoPermits.release()}
        }
    }
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
        photo?.let{Image(it.asImageBitmap(),"Product photo",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}?:Icon(AppDestination.PRODUCTS.icon,contentDescription=null,modifier=Modifier.size(32.dp),tint=MaterialTheme.colorScheme.onPrimaryContainer)
    }
}
