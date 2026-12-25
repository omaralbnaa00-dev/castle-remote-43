package com.omar.castleremote

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import android.graphics.Color

class MainActivity : Activity() {
    private lateinit var nsd: NsdManager
    private var discovery: NsdManager.DiscoveryListener? = null
    private lateinit var status: TextView
    private lateinit var results: TextView
    private lateinit var ip: EditText
    private val found = linkedMapOf<String, Int>()
    private val services = listOf("_androidtvremote2._tcp.", "_androidtvremote._tcp.")
    private var serviceIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nsd = getSystemService(NSD_SERVICE) as NsdManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(Color.rgb(12, 18, 31))
        }
        fun text(s: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
            text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
            setPadding(8, 12, 8, 12)
        }
        root.addView(text("CASTLE REMOTE 43", 25f))
        root.addView(text("ريموت التلفزيون عبر شبكة Wi‑Fi", 14f, Color.LTGRAY))
        val deviceInfo = text(
            "التلفزيون المحدد: CASTLE 43\n" +
            "عنوان MAC للواي فاي: E0:27:6C:51:91:C0\n" +
            "المعالج الرسومي: Mali-G31MP2 • 4 أنوية",
            13f, Color.rgb(190, 215, 255)
        )
        deviceInfo.setBackgroundColor(Color.rgb(27, 42, 66))
        root.addView(deviceInfo)
        status = text("العنوان المحفوظ للتلفزيون جاهز", 14f, Color.rgb(90, 220, 190))
        root.addView(status)
        val scan = Button(this).apply { text = "البحث عن التلفزيون"; setOnClickListener { startScan() } }
        root.addView(scan)
        ip = EditText(this).apply {
            hint = "عنوان التلفزيون"
            setSingleLine(); setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            setText("192.168.1.4")
        }
        root.addView(ip)
        root.addView(Button(this).apply {
            text = "اعتماد عنوان التلفزيون"
            setOnClickListener {
                val value = ip.text.toString().trim()
                if (value.matches(Regex("""\\d{1,3}(\\.\\d{1,3}){3}"""))) {
                    status.text = "تم اعتماد عنوان CASTLE: $value"
                } else status.text = "اكتب عنوان IP صحيحًا"
            }
        })
        root.addView(text("الأجهزة المكتشفة", 18f))
        results = text("لم يتم العثور على أجهزة بعد", 14f, Color.LTGRAY)
        root.addView(results)
        root.addView(text(
            "ملاحظة: بيانات المعالج وMAC تساعد في تحديد التلفزيون، لكنها لا تثبت دعم بروتوكول الريموت. يلزم اكتشاف خدمة التحكم أو بروتوكول بديل قبل تشغيل الأزرار.",
            12f, Color.YELLOW
        ))
        setContentView(ScrollView(this).apply { addView(root) })
        requestNeededPermissions()
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        if (Build.VERSION.SDK_INT < 33 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 42)
    }

    private fun startScan() {
        found.clear(); results.text = "جاري البحث..."
        serviceIndex = 0; discoverNext()
    }
    private fun discoverNext() {
        if (serviceIndex >= services.size) {
            results.text = if (found.isEmpty()) "لم يتم العثور على خدمة ريموت متوافقة. عنوان التلفزيون المحفوظ: 192.168.1.4"
            else found.entries.joinToString("\\n") { "${it.key} — المنفذ ${it.value}" }
            status.text = "انتهى البحث"
            return
        }
        val type = services[serviceIndex++]
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) { status.text = "جاري البحث عن $type" }
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("androidtvremote")) {
                    nsd.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(si: NsdServiceInfo) {
                            found[si.host?.hostAddress ?: si.serviceName] = si.port
                        }
                    })
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(regType: String) { discoverNext() }
            override fun onStartDiscoveryFailed(regType: String, errorCode: Int) {
                try { nsd.stopServiceDiscovery(this) } catch (_: Exception) {}
                discoverNext()
            }
            override fun onStopDiscoveryFailed(regType: String, errorCode: Int) {}
        }
        discovery = listener
        try {
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            android.os.Handler(mainLooper).postDelayed({
                try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) { discoverNext() }
            }, 5000)
        } catch (_: Exception) { discoverNext() }
    }
}
