package com.navermap.locationapp

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.naver.maps.map.LocationTrackingMode
import com.naver.maps.map.MapFragment
import com.naver.maps.map.NaverMap
import com.naver.maps.map.OnMapReadyCallback
import com.naver.maps.map.util.FusedLocationSource
import com.navermap.locationapp.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var binding: ActivityMainBinding
    private lateinit var locationSource: FusedLocationSource
    private var naverMap: NaverMap? = null

    private val permissionRequest =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            if (!locationSource.onRequestPermissionsResult(
                    LOCATION_PERMISSION_REQUEST_CODE,
                    REQUIRED_PERMISSIONS,
                    REQUIRED_PERMISSIONS.map {
                        if (ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED) {
                            PackageManager.PERMISSION_GRANTED
                        } else {
                            PackageManager.PERMISSION_DENIED
                        }
                    }.toIntArray()
                )
            ) {
                return@registerForActivityResult
            }
            if (!locationSource.isActivated) {
                naverMap?.locationTrackingMode = LocationTrackingMode.None
                binding.statusText.text = getString(R.string.status_permission_denied)
                showPermissionRationaleDialog()
            } else {
                startLocationTracking()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        locationSource = FusedLocationSource(this, LOCATION_PERMISSION_REQUEST_CODE)

        val mapFragment = supportFragmentManager.findFragmentById(R.id.mapFragment) as MapFragment
        mapFragment.getMapAsync(this)

        binding.myLocationButton.setOnClickListener {
            if (hasLocationPermission()) {
                startLocationTracking()
            } else {
                permissionRequest.launch(REQUIRED_PERMISSIONS)
            }
        }
    }

    override fun onMapReady(map: NaverMap) {
        naverMap = map
        map.locationSource = locationSource
        map.uiSettings.isLocationButtonEnabled = false

        map.addOnLocationChangeListener {
            binding.statusText.text = getString(R.string.status_located)
        }

        if (hasLocationPermission()) {
            startLocationTracking()
        } else {
            permissionRequest.launch(REQUIRED_PERMISSIONS)
        }
    }

    private fun startLocationTracking() {
        binding.statusText.text = getString(R.string.status_locating)
        naverMap?.locationTrackingMode = LocationTrackingMode.Follow
    }

    private fun hasLocationPermission(): Boolean =
        REQUIRED_PERMISSIONS.any {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun showPermissionRationaleDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.permission_rationale_title)
            .setMessage(R.string.permission_rationale_message)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                val intent = android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(intent)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        private const val LOCATION_PERMISSION_REQUEST_CODE = 1000
        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}
