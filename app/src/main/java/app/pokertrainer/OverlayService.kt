package app.pokertrainer

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings.canDrawOverlays
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Floats a small + / − button over other apps, which shows and hides the hand chart. Both can be dragged. */
class OverlayService : Service(), SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry get() = savedState.savedStateRegistry

    private lateinit var windows: WindowManager
    private var chart: FloatingWindow? = null
    private var button: FloatingWindow? = null

    /** The space between the system bars, in pixels. */
    private var screen by mutableStateOf(Point())

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        if (canDrawOverlays(this)) showWindows()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || button == null) {
            stopSelf()
        } else {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        measureScreen()
    }

    /** Fits both windows to the screen as it is now. */
    private fun measureScreen() {
        if (button == null) return
        screen = screenSize()
        chart?.place()
        button?.place()
    }

    override fun onDestroy() {
        isOn = false
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        listOfNotNull(chart, button).forEach { windows.removeView(it) }
        super.onDestroy()
    }

    private fun showWindows() {
        val context = windowContext()
        windows = context.getSystemService(WindowManager::class.java)
        screen = screenSize()
        if (context !== this) {
            // When the screen turns, this context can learn the new size later than the service does.
            context.registerComponentCallbacks(object : ComponentCallbacks {
                override fun onConfigurationChanged(newConfig: Configuration) = measureScreen()

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = Unit
            })
        }
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        val chart = FloatingWindow(context, "Hand chart", across = 0.5f, down = 0.5f)
        val settings = (application as PokerApplication).settings
        chart.addView(ComposeView(context).apply {
            setContent {
                with(LocalDensity.current) { FloatingChart(settings.current, screen.x.toDp(), screen.y.toDp()) }
            }
        })
        chart.visibility = View.GONE

        // Added last, so the button stays on top of the chart.
        val button = FloatingWindow(context, "Hand chart button", across = 1f, down = 0.15f)
        val density = resources.displayMetrics.density
        val icon = ImageView(context).apply {
            setBackgroundResource(R.drawable.overlay_button)
            scaleType = ImageView.ScaleType.CENTER
        }
        val size = (40 * density).roundToInt()
        val margin = (4 * density).roundToInt()
        button.addView(icon, FrameLayout.LayoutParams(size, size).apply { setMargins(margin, margin, margin, margin) })

        fun showChart(show: Boolean) {
            chart.visibility = if (show) View.VISIBLE else View.GONE
            icon.setImageResource(if (show) R.drawable.ic_remove else R.drawable.ic_add)
            button.contentDescription = if (show) "Hide hand chart" else "Show hand chart"
        }
        showChart(false)
        button.setOnClickListener { showChart(chart.visibility != View.VISIBLE) }

        listOf(chart, button).forEach { windows.addView(it, it.params) }
        this.chart = chart
        this.button = button
        isOn = true
    }

    /** A context that knows the screen the windows are on. */
    private fun windowContext(): Context {
        if (Build.VERSION.SDK_INT < 30) return this
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        return createDisplayContext(display).createWindowContext(WINDOW_TYPE, null)
    }

    private fun screenSize(): Point {
        if (Build.VERSION.SDK_INT < 30) {
            @Suppress("DEPRECATION")
            return Point().also { windows.defaultDisplay.getSize(it) }
        }
        val metrics = windows.currentWindowMetrics
        val bars = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
        )
        return Point(
            metrics.bounds.width() - bars.left - bars.right,
            metrics.bounds.height() - bars.top - bars.bottom,
        )
    }

    /**
     * A window that follows the finger. [across] and [down] say where it is, from 0 to 1, so that it
     * keeps its place when the screen turns or the window changes size.
     */
    @SuppressLint("ViewConstructor")
    private inner class FloatingWindow(
        context: Context,
        name: String,
        private var across: Float,
        private var down: Float,
    ) : FrameLayout(context) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WINDOW_TYPE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = name
            gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= 30) isFitInsetsIgnoringVisibility = true
        }

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        init {
            setViewTreeLifecycleOwner(this@OverlayService)
            setViewTreeSavedStateRegistryOwner(this@OverlayService)
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { place() } }
        }

        // Android tries wrapped windows at 320 dp wide first, which would cut off the chart.
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST) {
                MeasureSpec.makeMeasureSpec(screen.x, MeasureSpec.AT_MOST)
            } else {
                widthMeasureSpec
            }
            super.onMeasure(width, heightMeasureSpec)
        }

        fun place() {
            if (!isAttachedToWindow || width == 0) return
            moveTo((across * (screen.x - width)).roundToInt(), (down * (screen.y - height)).roundToInt())
        }

        private fun dragTo(x: Int, y: Int) {
            across = (x.toFloat() / maxOf(1, screen.x - width)).coerceIn(0f, 1f)
            down = (y.toFloat() / maxOf(1, screen.y - height)).coerceIn(0f, 1f)
            place()
        }

        private fun moveTo(x: Int, y: Int) {
            if (x == params.x && y == params.y) return
            params.x = x
            params.y = y
            windows.updateViewLayout(this, params)
        }

        override fun onInterceptTouchEvent(event: MotionEvent) = true

        // Screen coordinates, because the window itself moves during a drag.
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (hypot(dx, dy) > touchSlop) dragging = true
                    if (dragging) dragTo(startX + dx.roundToInt(), startY + dy.roundToInt())
                }
                MotionEvent.ACTION_UP -> if (!dragging) performClick()
            }
            return true
        }
    }

    private fun notification(): Notification {
        val channel = NotificationChannel(CHANNEL_ID, "Floating chart", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay)
            .setContentTitle("Floating chart is on")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null as Icon?, "Turn off", stop).build())
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val ACTION_STOP = "app.pokertrainer.STOP_OVERLAY"
        private const val CHANNEL_ID = "overlay"
        private const val NOTIFICATION_ID = 1
        private const val WINDOW_TYPE = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

        var isOn by mutableStateOf(false)
            private set

        fun start(context: Context) {
            context.startService(Intent(context, OverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
