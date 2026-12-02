package com.example.apkpetakampus

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.CircleAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationClickListener
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createCircleAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar

class MainActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var pointManager: PointAnnotationManager
    private lateinit var circleManager: CircleAnnotationManager
    private lateinit var locationManager: LocationManager

    private var titikRumah: Point? = null
    private var titikKampus: Point? = null

    private val locationPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions.getOrDefault(Manifest.permission.ACCESS_FINE_LOCATION, false)
        val coarseGranted = permissions.getOrDefault(Manifest.permission.ACCESS_COARSE_LOCATION, false)
        if (fineGranted || coarseGranted) {
            ambilLokasiGps()
        } else {
            Toast.makeText(this, "Izin lokasi ditolak pengguna", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mapView = findViewById(R.id.mapView)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        // Atur margin elemen bawaan Mapbox agar tidak tertimpa bar tombol
        mapView.scalebar.marginTop = 170f
        mapView.logo.marginBottom = 170f
        mapView.attribution.marginBottom = 170f

        // Inisialisasi Annotation Manager
        val annotationApi = mapView.annotations
        pointManager = annotationApi.createPointAnnotationManager()
        circleManager = annotationApi.createCircleAnnotationManager()

        // Muat style default & gambar data GeoJSON
        mapView.mapboxMap.loadStyle(Style.STANDARD) {
            muatDataGeoJson()
        }

        // Event klik marker -> Toast + setCamera
        pointManager.addClickListener(OnPointAnnotationClickListener { annotation ->
            val namaLokasi = annotation.textField ?: "Lokasi Terpilih"
            Toast.makeText(this, "Lokasi: $namaLokasi", Toast.LENGTH_SHORT).show()

            mapView.mapboxMap.setCamera(
                CameraOptions.Builder()
                    .center(annotation.point)
                    .zoom(17.5)
                    .pitch(30.0)
                    .build()
            )
            true
        })

        // Tombol ganti style peta
        findViewById<Button>(R.id.btnStyleStandard).setOnClickListener {
            mapView.mapboxMap.loadStyle(Style.STANDARD)
        }
        findViewById<Button>(R.id.btnStyleSatelit).setOnClickListener {
            mapView.mapboxMap.loadStyle(Style.STANDARD_SATELLITE)
        }
        findViewById<Button>(R.id.btnStyleDark).setOnClickListener {
            mapView.mapboxMap.loadStyle(Style.DARK)
        }

        // Tombol fokus kamera ke area kampus & rute rumah
        findViewById<Button>(R.id.btnFokusKampus).setOnClickListener {
            titikKampus?.let { fokusKamera(it, 17.5) }
        }
        findViewById<Button>(R.id.btnFokusRumah).setOnClickListener {
            titikRumah?.let { fokusKamera(it, 12.2) }
        }

        // Tombol servis lokasi GPS
        findViewById<Button>(R.id.btnLokasiSaya).setOnClickListener {
            cekDanMintaIzinLokasi()
        }
    }

    private fun muatDataGeoJson() {
        val jsonString = assets.open("kampus_stmijakarta.geojson")
            .bufferedReader().use { it.readText() }
        val featureCollection = FeatureCollection.fromJson(jsonString)

        val polylineManager = mapView.annotations.createPolylineAnnotationManager()

        // Daftar label & warna ikon berbeda untuk 6 titik berurutan
        val daftarLabel = listOf(
            "Rumah Said (Pondok Ungu Permai)",
            "Gerbang Utama Politeknik STMI Jakarta",
            "Gedung Kuliah Utama STMI",
            "Area Parkir Kampus STMI",
            "Kantin Kampus STMI",
            "Masjid Nurul Ilmi / Musala STMI"
        )
        val daftarWarna = listOf(
            "#7C3AED", // Ungu - Rumah
            "#DC2626", // Merah - Gerbang Utama
            "#2563EB", // Biru - Gedung Kuliah
            "#D97706", // Oranye - Parkiran
            "#059669", // Hijau - Kantin
            "#0891B2"  // Cyan - Musala
        )

        var indeksTitik = 0

        featureCollection.features()?.forEach { feature ->
            when (val geom = feature.geometry()) {
                is Point -> {
                    val nama = daftarLabel.getOrElse(indeksTitik) { "Fasilitas Kampus #${indeksTitik + 1}" }
                    val warnaHex = daftarWarna.getOrElse(indeksTitik) { "#2563EB" }
                    val ikonPin = buatBitmapPin(Color.parseColor(warnaHex))

                    if (indeksTitik == 0) titikRumah = geom
                    if (indeksTitik == 1) titikKampus = geom

                    pointManager.create(
                        PointAnnotationOptions()
                            .withPoint(geom)
                            .withIconImage(ikonPin)
                            .withTextField(nama)
                            .withTextSize(11.5)
                            .withTextColor("#FFFFFF")
                            .withTextHaloColor("#0F172A")
                            .withTextHaloWidth(1.5)
                            .withTextOffset(listOf(0.0, 1.6))
                    )
                    indeksTitik++
                }

                is LineString -> {
                    polylineManager.create(
                        PolylineAnnotationOptions()
                            .withPoints(geom.coordinates())
                            .withLineColor("#F59E0B")
                            .withLineWidth(5.5)
                    )
                }
            }
        }

        // Arahkan kamera awal ke area Kampus STMI Jakarta
        (titikKampus ?: titikRumah)?.let {
            fokusKamera(it, 16.5)
        }
    }

    private fun fokusKamera(target: Point, zoomLevel: Double) {
        mapView.mapboxMap.setCamera(
            CameraOptions.Builder()
                .center(target)
                .zoom(zoomLevel)
                .pitch(0.0)
                .bearing(0.0)
                .build()
        )
    }

    private fun cekDanMintaIzinLokasi() {
        val fineOk = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseOk = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineOk || coarseOk) {
            ambilLokasiGps()
        } else {
            locationPermissionRequest.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun ambilLokasiGps() {
        Toast.makeText(this, "Mencari koordinat GPS...", Toast.LENGTH_SHORT).show()

        val provider = when {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }

        if (provider == null) {
            Toast.makeText(this, "Aktifkan GPS di pengaturan emulator", Toast.LENGTH_SHORT).show()
            return
        }

        val lastLoc = locationManager.getLastKnownLocation(provider)
        if (lastLoc != null) {
            tampilkanPosisiUser(Point.fromLngLat(lastLoc.longitude, lastLoc.latitude))
        }

        locationManager.requestSingleUpdate(provider, LocationListener { location ->
            tampilkanPosisiUser(Point.fromLngLat(location.longitude, location.latitude))
        }, null)
    }

    private fun tampilkanPosisiUser(userPoint: Point) {
        circleManager.deleteAll()
        circleManager.create(
            CircleAnnotationOptions()
                .withPoint(userPoint)
                .withCircleRadius(10.0)
                .withCircleColor("#3B82F6")
                .withCircleStrokeWidth(3.0)
                .withCircleStrokeColor("#FFFFFF")
        )
        fokusKamera(userPoint, 16.0)
        Toast.makeText(
            this,
            "Posisi Saya: ${String.format("%.5f", userPoint.latitude())}, ${String.format("%.5f", userPoint.longitude())}",
            Toast.LENGTH_SHORT
        ).show()
    }

    // Membuat ikon pin marker warna-warni secara programatik (tanpa file drawable terpisah)
    private fun buatBitmapPin(warna: Int): Bitmap {
        val size = 72
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = warna
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }

        // Kepala lingkaran pin
        val cx = size / 2f
        val cy = size * 0.36f
        val radius = size * 0.28f
        canvas.drawCircle(cx, cy, radius, paint)
        canvas.drawCircle(cx, cy, radius, borderPaint)

        // Ujung runcing bawah pin
        val path = Path().apply {
            moveTo(cx - radius * 0.7f, cy + radius * 0.5f)
            lineTo(cx + radius * 0.7f, cy + radius * 0.5f)
            lineTo(cx, size * 0.92f)
            close()
        }
        canvas.drawPath(path, paint)

        // Titik putih tengah
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius * 0.35f, innerPaint)

        return bitmap
    }
}