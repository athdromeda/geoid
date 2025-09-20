package com.lfnu.geoidheight;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import org.geoid.Geoid;

public class MainActivity extends AppCompatActivity implements LocationListener {

    private LocationManager locationManager;
    private TextView altitudeTextView;
    private static final int LOCATION_PERMISSION_REQUEST_CODE = 1; // Unique code for permission request

    private Geoid geoid;

    private File copyAssetToFile(String assetName) throws IOException {
        File outFile = new File(getFilesDir(), assetName);
        if (!outFile.exists()) { // Only copy once
            try (InputStream in = getAssets().open(assetName);
                 OutputStream out = new FileOutputStream(outFile)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }
        }
        return outFile;
    }


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        // setContentView(R.layout.activity_main); // We'll set the TextView directly for this example

        // Initialize TextView
        altitudeTextView = new TextView(this);
        altitudeTextView.setTextSize(24f); // Set text size for better visibility
        altitudeTextView.setPadding(50, 50, 50, 50); // Add some padding
        setContentView(altitudeTextView); // Set the TextView as the content view

        try {
            File modelFile = copyAssetToFile("egm2008-5.pgm");
            geoid = new Geoid("egm2008-5", modelFile.getParent(), true, false);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to load geoid model", Toast.LENGTH_LONG).show();
        }


        // This part is for handling window insets with EdgeToEdge,
        // you might adjust it based on your full layout if you use R.layout.activity_main
        ViewCompat.setOnApplyWindowInsetsListener(altitudeTextView, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left + 50, systemBars.top + 50, systemBars.right + 50, systemBars.bottom + 50);
            return insets;
        });

        setTitle("GPS Altitude Tracker"); // Set an activity title

        // Check for location permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            // Permission is not granted, request it
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    LOCATION_PERMISSION_REQUEST_CODE);
        } else {
            // Permission has already been granted
            startLocationUpdates();
        }
    }

    private void startLocationUpdates() {
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        if (locationManager == null) {
            altitudeTextView.setText("Location service not available.");
            Toast.makeText(this, "Location service not available", Toast.LENGTH_LONG).show();
            return;
        }

        // Check if GPS is enabled
        if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            Toast.makeText(this, "Please enable GPS", Toast.LENGTH_LONG).show();
            altitudeTextView.setText("GPS is disabled. Please enable it.");
            return;
        }

        // Check for permission again before requesting updates (belt and suspenders)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            try {
                // Request location updates
                // Parameters: provider, minTime (milliseconds), minDistance (meters), listener
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        5000, // 5 seconds
                        5,    // 5 meters
                        this  // MainActivity implements LocationListener
                );
                altitudeTextView.setText("Waiting for altitude...");
            } catch (SecurityException e) {
                e.printStackTrace();
                Toast.makeText(this, "Permission denied to access location: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                altitudeTextView.setText("Permission Denied.");
            }
        } else {
            altitudeTextView.setText("Location permission not granted.");
        }
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        if (location.hasAltitude() && geoid != null) {
            double ellipsoidalHeight = location.getAltitude();
            double geoidHeight = geoid.computeGeoidHeight(location.getLatitude(), location.getLongitude());
            double orthometricHeight = ellipsoidalHeight - geoidHeight;

            altitudeTextView.setText(String.format(
                    "Ellipsoidal: %.2f m\nGeoid: %.2f m\nMSL: %.2f m",
                    ellipsoidalHeight, geoidHeight, orthometricHeight
            ));
        } else {
            altitudeTextView.setText("Altitude not available");
        }

    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
        // Called when the provider status changes.
        // You might want to update the UI based on status (e.g., GPS temporarily unavailable)
    }

    @Override
    public void onProviderEnabled(@NonNull String provider) {
        Toast.makeText(this, "GPS Enabled", Toast.LENGTH_SHORT).show();
        // If GPS is enabled, try to start updates again
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        }
    }

    @Override
    public void onProviderDisabled(@NonNull String provider) {
        Toast.makeText(this, "GPS Disabled", Toast.LENGTH_SHORT).show();
        altitudeTextView.setText("GPS is disabled. Please enable it.");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission was granted
                Toast.makeText(this, "Location Permission Granted", Toast.LENGTH_SHORT).show();
                startLocationUpdates();
            } else {
                // Permission denied
                Toast.makeText(this, "Location Permission Denied", Toast.LENGTH_SHORT).show();
                altitudeTextView.setText("Location Permission Denied. Cannot get altitude.");
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Stop listening to location updates to save battery
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(this);
            } catch (SecurityException e) {
                // This might happen if permissions were revoked while the app was running
                e.printStackTrace();
            }
        }
    }
}
