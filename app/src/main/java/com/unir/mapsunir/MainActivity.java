package com.unir.mapsunir;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements OnMapReadyCallback, SensorEventListener {

    private static final LatLng CAMPUS_UNIR_PVH = new LatLng(-8.8364, -63.8726);
    private static final float ZOOM_CAMPUS = 16.5f;

    private GoogleMap googleMap;
    private PontosDbHelper dbHelper;
    private FusedLocationProviderClient fusedLocationClient;
    private SensorManager sensorManager;
    private Sensor acelerometro;
    private Sensor magnetometro;

    private final float[] gravidade = new float[3];
    private final float[] geomagnetico = new float[3];
    private final float[] matrizRotacao = new float[9];
    private final float[] orientacao = new float[3];
    private boolean temGravidade = false;
    private boolean temMagnetico = false;
    private boolean sensoresDisponiveis = false;

    private ChipGroup chipGroupCategoria;
    private ImageView imgSetaBussola;
    private TextView textDirecaoBussola;
    private TextView textStatusSensores;
    private FloatingActionButton fabMinhaLocalizacao;

    private String filtroAtual = PontosDbHelper.CAT_TODOS;
    private final Map<String, PontoAcessibilidade> mapaMarcadores = new HashMap<>();
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String[]> permissaoLocalizacaoLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if (Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse)) {
                    ativarMinhaLocalizacao();
                } else {
                    Toast.makeText(
                            this,
                            "Permissão de localização negada. Mapa e cadastro por toque continuam ativos.",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new PontosDbHelper(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        chipGroupCategoria = findViewById(R.id.chipGroupCategoria);
        imgSetaBussola = findViewById(R.id.imgSetaBussola);
        textDirecaoBussola = findViewById(R.id.textDirecaoBussola);
        textStatusSensores = findViewById(R.id.textStatusSensores);
        fabMinhaLocalizacao = findViewById(R.id.fabMinhaLocalizacao);

        configurarSensoresBussola();
        configurarFiltros();

        fabMinhaLocalizacao.setOnClickListener(v -> solicitarOuAtivarLocalizacao());

        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.mapaFragment);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
    }

    private void configurarSensoresBussola() {
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            acelerometro = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            magnetometro = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }

        sensoresDisponiveis = (acelerometro != null && magnetometro != null);
        if (!sensoresDisponiveis) {
            textStatusSensores.setText("Sensor de bússola indisponível neste dispositivo.");
            textDirecaoBussola.setText("--°");
        } else {
            textStatusSensores.setText("Bússola ativa");
        }
    }

    private void configurarFiltros() {
        chipGroupCategoria.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                filtroAtual = PontosDbHelper.CAT_TODOS;
            } else {
                int id = checkedIds.get(0);
                if (id == R.id.chipRampa) {
                    filtroAtual = PontosDbHelper.CAT_RAMPA;
                } else if (id == R.id.chipElevador) {
                    filtroAtual = PontosDbHelper.CAT_ELEVADOR;
                } else if (id == R.id.chipObstaculo) {
                    filtroAtual = PontosDbHelper.CAT_OBSTACULO;
                } else {
                    filtroAtual = PontosDbHelper.CAT_TODOS;
                }
            }
            recarregarMarcadores();
        });
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        this.googleMap = map;
        googleMap.getUiSettings().setZoomControlsEnabled(true);
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(CAMPUS_UNIR_PVH, ZOOM_CAMPUS));

        googleMap.setOnMapClickListener(this::abrirDialogCadastroPonto);
        googleMap.setOnMarkerClickListener(marker -> {
            PontoAcessibilidade ponto = mapaMarcadores.get(marker.getId());
            if (ponto != null) {
                abrirDialogDetalhesPonto(ponto);
                return true;
            }
            return false;
        });

        recarregarMarcadores();
    }

    private void recarregarMarcadores() {
        if (googleMap == null) return;

        googleMap.clear();
        mapaMarcadores.clear();

        List<PontoAcessibilidade> pontos = dbHelper.listarPontos(filtroAtual);
        for (PontoAcessibilidade ponto : pontos) {
            LatLng posicao = new LatLng(ponto.getLatitude(), ponto.getLongitude());
            MarkerOptions opcoes = new MarkerOptions()
                    .position(posicao)
                    .title(ponto.getTitulo() + " (" + ponto.getCategoria() + ")")
                    .snippet(ponto.getDescricao())
                    .icon(BitmapDescriptorFactory.defaultMarker(corPorCategoria(ponto.getCategoria())));

            Marker marker = googleMap.addMarker(opcoes);
            if (marker != null) {
                mapaMarcadores.put(marker.getId(), ponto);
            }
        }
    }

    private float corPorCategoria(String categoria) {
        if (PontosDbHelper.CAT_RAMPA.equalsIgnoreCase(categoria)) {
            return BitmapDescriptorFactory.HUE_GREEN;
        }
        if (PontosDbHelper.CAT_ELEVADOR.equalsIgnoreCase(categoria)) {
            return BitmapDescriptorFactory.HUE_AZURE;
        }
        if (PontosDbHelper.CAT_OBSTACULO.equalsIgnoreCase(categoria)) {
            return BitmapDescriptorFactory.HUE_RED;
        }
        return BitmapDescriptorFactory.HUE_ORANGE;
    }

    private void abrirDialogCadastroPonto(LatLng latLng) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_cadastro_ponto, null);
        TextView textCoordenadas = view.findViewById(R.id.textCoordenadasCadastro);
        TextInputEditText editTitulo = view.findViewById(R.id.editTitulo);
        Spinner spinnerCategoria = view.findViewById(R.id.spinnerCategoria);
        TextInputEditText editDescricao = view.findViewById(R.id.editDescricao);

        textCoordenadas.setText(String.format(
                Locale.getDefault(),
                "Coordenadas: %.6f, %.6f",
                latLng.latitude,
                latLng.longitude
        ));

        String[] categorias = {
                PontosDbHelper.CAT_RAMPA,
                PontosDbHelper.CAT_ELEVADOR,
                PontosDbHelper.CAT_OBSTACULO
        };
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                categorias
        );
        spinnerCategoria.setAdapter(spinnerAdapter);

        new AlertDialog.Builder(this)
                .setTitle("Novo ponto de acessibilidade")
                .setView(view)
                .setPositiveButton("Salvar", (dialog, which) -> {
                    String titulo = editTitulo.getText() != null ? editTitulo.getText().toString().trim() : "";
                    String descricao = editDescricao.getText() != null ? editDescricao.getText().toString().trim() : "";
                    String categoria = (String) spinnerCategoria.getSelectedItem();

                    if (titulo.isEmpty()) {
                        titulo = "Ponto sem título";
                    }
                    if (descricao.isEmpty()) {
                        descricao = "Sem descrição informada.";
                    }

                    dbHelper.inserirPonto(titulo, categoria, descricao, latLng.latitude, latLng.longitude);
                    recarregarMarcadores();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void abrirDialogDetalhesPonto(PontoAcessibilidade ponto) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_detalhes_ponto, null);
        TextView textCategoria = view.findViewById(R.id.textDetalheCategoria);
        TextView textDescricao = view.findViewById(R.id.textDetalheDescricao);
        TextView textCoordenadas = view.findViewById(R.id.textDetalheCoordenadas);
        TextView textEndereco = view.findViewById(R.id.textDetalheEndereco);

        textCategoria.setText("Categoria: " + ponto.getCategoria());
        textDescricao.setText("Descrição: " + ponto.getDescricao());
        textCoordenadas.setText(String.format(
                Locale.getDefault(),
                "Coordenadas: %.6f, %.6f",
                ponto.getLatitude(),
                ponto.getLongitude()
        ));
        textEndereco.setText("Endereço: Consultando...");

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(ponto.getTitulo())
                .setView(view)
                .setPositiveButton("Fechar", null)
                .create();

        dialog.show();

        executorService.execute(() -> {
            String enderecoTexto = buscarEndereco(ponto.getLatitude(), ponto.getLongitude());
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    textEndereco.setText("Endereço: " + enderecoTexto);
                }
            });
        });
    }

    private String buscarEndereco(double latitude, double longitude) {
        if (!Geocoder.isPresent()) {
            return "Indisponível";
        }
        try {
            Geocoder geocoder = new Geocoder(this, new Locale("pt", "BR"));
            List<Address> enderecos = geocoder.getFromLocation(latitude, longitude, 1);
            if (enderecos != null && !enderecos.isEmpty()) {
                Address addr = enderecos.get(0);
                String linha = addr.getAddressLine(0);
                if (linha != null && !linha.trim().isEmpty()) {
                    return linha;
                }
            }
        } catch (IOException | IllegalArgumentException ignored) {
        }
        return "Indisponível";
    }

    private void solicitarOuAtivarLocalizacao() {
        boolean temFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean temCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (temFine || temCoarse) {
            ativarMinhaLocalizacao();
        } else {
            permissaoLocalizacaoLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    private void ativarMinhaLocalizacao() {
        if (googleMap == null) return;
        boolean temFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean temCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (!temFine && !temCoarse) return;

        googleMap.setMyLocationEnabled(true);
        fusedLocationClient.getLastLocation().addOnSuccessListener(this, location -> {
            if (location != null && googleMap != null) {
                LatLng atual = new LatLng(location.getLatitude(), location.getLongitude());
                googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(atual, 17f));
            } else {
                Toast.makeText(this, "Localização atual indisponível no momento.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sensoresDisponiveis && sensorManager != null) {
            sensorManager.registerListener(this, acelerometro, SensorManager.SENSOR_DELAY_UI);
            sensorManager.registerListener(this, magnetometro, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!sensoresDisponiveis) return;

        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, gravidade, 0, 3);
            temGravidade = true;
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, geomagnetico, 0, 3);
            temMagnetico = true;
        }

        if (temGravidade && temMagnetico) {
            boolean sucesso = SensorManager.getRotationMatrix(matrizRotacao, null, gravidade, geomagnetico);
            if (sucesso) {
                SensorManager.getOrientation(matrizRotacao, orientacao);
                float azimuteRad = orientacao[0];
                float azimuteDeg = (float) Math.toDegrees(azimuteRad);
                int graus = ((Math.round(azimuteDeg) % 360) + 360) % 360;

                String direcao = obterDirecaoCardeal(graus);
                textDirecaoBussola.setText(graus + "° " + direcao);
                imgSetaBussola.setRotation(-graus);
                textStatusSensores.setText("Bússola ativa");
                textStatusSensores.setTextColor(Color.DKGRAY);
            }
        }
    }

    private String obterDirecaoCardeal(int graus) {
        if (graus >= 338 || graus < 23) return "Norte";
        if (graus < 68) return "Nordeste";
        if (graus < 113) return "Leste";
        if (graus < 158) return "Sudeste";
        if (graus < 203) return "Sul";
        if (graus < 248) return "Sudoeste";
        if (graus < 293) return "Oeste";
        return "Noroeste";
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executorService.shutdown();
    }
}