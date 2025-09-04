package com.example.appmiposicion;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;

import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.io.File;
import java.util.List;
import java.util.Locale;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.Response;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;

public class MainActivity extends AppCompatActivity {

    private TextView tv_coordenadas, tv_direccion, tv_clima;
    private Button btn_buscar;
    private MapView mapView;

    private FusedLocationProviderClient fusedLocationProviderClient;
    private LocationCallback locationCallback;

    private static final int Codigo_COARSE = 500;
    private static final int RADIO_METROS = 50;
    private GeoPoint centroRango;
    private Marker markerPersonaje;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Configuration.getInstance().setUserAgentValue(getPackageName());
        Configuration.getInstance().setOsmdroidBasePath(new File(getCacheDir().getAbsolutePath(), "osmdroid"));
        Configuration.getInstance().setOsmdroidTileCache(new File(getCacheDir().getAbsolutePath(), "osmdroid/tiles"));

        setContentView(R.layout.activity_main);

        tv_coordenadas = findViewById(R.id.tvCoordenadas);
        tv_direccion = findViewById(R.id.tvDireccion);
        mapView = findViewById(R.id.mapView);
        btn_buscar = findViewById(R.id.btn_buscar);
        tv_clima = findViewById(R.id.tv_clima);

        fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(this);

        mapView.setMultiTouchControls(true);
        mapView.getController().setZoom(18.0);

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                if (locationResult == null) return;

                for (Location ubicacion : locationResult.getLocations()) {
                    actualizarUbicacion(ubicacion);
                }
            }
        };

        btn_buscar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PedirPermisosDeUbicacion();
            }
        });
    }

    public void PedirPermisosDeUbicacion() {
        if (ActivityCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.INTERNET},
                    Codigo_COARSE
            );
        } else {
            iniciarActualizacionesUbicacion();
        }
    }

    private void iniciarActualizacionesUbicacion() {
        LocationRequest locationRequest = LocationRequest.create();
        locationRequest.setInterval(3000);
        locationRequest.setFastestInterval(1000);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationProviderClient.requestLocationUpdates(locationRequest, locationCallback, null);
        }
    }

    private void actualizarUbicacion(Location ubicacion) {
        if (ubicacion == null) return;

        double latitud = ubicacion.getLatitude();
        double longitud = ubicacion.getLongitude();

        tv_coordenadas.setText("Coordenadas:\nLatitud: " + latitud + "\nLongitud: " + longitud);

        Geocoder geocoder = new Geocoder(this, Locale.ENGLISH);
        try {
            List<Address> direcciones = geocoder.getFromLocation(latitud, longitud, 1);
            tv_direccion.setText(direcciones.get(0).getAddressLine(0));
        } catch (Exception e) {
            tv_direccion.setText("Error: " + e.getMessage());
        }

        GeoPoint punto = new GeoPoint(latitud, longitud);
        mapView.getController().setCenter(punto);

        if (centroRango == null) {
            centroRango = punto;
        }

        Marker marker = new Marker(mapView);
        marker.setPosition(centroRango);
        marker.setTitle("Punto de inicio");
        mapView.getOverlays().add(marker);
        mapView.invalidate();

        if (mapView.getOverlays().size() <= 1) {
            Polygon circle = new Polygon(mapView);
            circle.setPoints(Polygon.pointsAsCircle(centroRango, RADIO_METROS));
            circle.setFillColor(0x12121212);
            circle.setStrokeColor(0xFF3F51B5);
            circle.setStrokeWidth(4f);
            mapView.getOverlays().add(circle);
        }

        if (markerPersonaje == null) {
            markerPersonaje = new Marker(mapView);
            markerPersonaje.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            markerPersonaje.setTitle("Estoy aqui");
            markerPersonaje.setIcon(getResources().getDrawable(R.drawable.persona, getTheme()));
            mapView.getOverlays().add(markerPersonaje);
        }

        markerPersonaje.setPosition(punto);
        mapView.invalidate();

        Location locCentro = crearUbicacion(centroRango.getLatitude(), centroRango.getLongitude());
        double distancia = ubicacion.distanceTo(locCentro);

        if (distancia > RADIO_METROS) {
            Toast.makeText(this, "¡Fuera de rango! Has salido del área establecida.", Toast.LENGTH_LONG).show();
        }

        // 🔽 CLIMA: Solicitud a OpenWeatherMap mejorada
        String apikey = "47344d8c68ae55e3100c7f2844f6926c";
        String URL = "https://api.openweathermap.org/data/2.5/weather?lat=" + latitud + "&lon="
                + longitud + "&appid=" + apikey + "&units=metric&lang=es";

        RequestQueue queue = Volley.newRequestQueue(MainActivity.this);

        JsonObjectRequest requestObject = new JsonObjectRequest(Request.Method.GET, URL, null, new Response.Listener<JSONObject>() {
            @Override
            public void onResponse(JSONObject respuesta) {
                try {
                    JSONObject main = respuesta.getJSONObject("main");
                    double temperatura = main.getDouble("temp");
                    double sensacion = main.getDouble("feels_like");
                    int humedad = main.getInt("humidity");
                    int presion = main.getInt("pressure");

                    JSONObject viento = respuesta.getJSONObject("wind");
                    double velocidadViento = viento.getDouble("speed");
                    int direccionViento = viento.getInt("deg");

                    String descripcion = respuesta.getJSONArray("weather").getJSONObject(0).getString("description");

                    String infoClima = "Clima: " + temperatura + "°C (" + descripcion + ")\n" +
                            "Sensación térmica: " + sensacion + "°C\n" +
                            "Humedad: " + humedad + "%\n" +
                            "Presión: " + presion + " hPa\n" +
                            "Viento: " + velocidadViento + " m/s, dirección: " + direccionViento + "°";

                    tv_clima.setText(infoClima);

                } catch (Exception e) {
                    tv_clima.setText("Error al obtener el clima: " + e.getMessage());
                }
            }
        }, new Response.ErrorListener() {
            @Override
            public void onErrorResponse(VolleyError volleyError) {
                tv_clima.setText("Error Volley: " + volleyError.getMessage());
            }
        });

        queue.add(requestObject);
    }

    private Location crearUbicacion(double lat, double lon) {
        Location loc = new Location("");
        loc.setLatitude(lat);
        loc.setLongitude(lon);
        return loc;
    }
}
