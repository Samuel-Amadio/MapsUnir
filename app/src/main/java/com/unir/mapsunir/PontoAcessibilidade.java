package com.unir.mapsunir;

public class PontoAcessibilidade {
    private final long id;
    private final String titulo;
    private final String categoria;
    private final String descricao;
    private final double latitude;
    private final double longitude;

    public PontoAcessibilidade(long id, String titulo, String categoria, String descricao, double latitude, double longitude) {
        this.id = id;
        this.titulo = titulo;
        this.categoria = categoria;
        this.descricao = descricao;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public long getId() {
        return id;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getCategoria() {
        return categoria;
    }

    public String getDescricao() {
        return descricao;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }
}