package com.unir.mapsunir;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class PontosDbHelper extends SQLiteOpenHelper {

    public static final String CAT_TODOS = "Todos";
    public static final String CAT_RAMPA = "Rampa";
    public static final String CAT_ELEVADOR = "Elevador";
    public static final String CAT_OBSTACULO = "Obstáculo";

    private static final String DB_NAME = "mapa_acessibilidade_unir.db";
    private static final int DB_VERSION = 1;

    private static final String TABELA_PONTOS = "pontos_acessibilidade";
    private static final String COL_ID = "id";
    private static final String COL_TITULO = "titulo";
    private static final String COL_CATEGORIA = "categoria";
    private static final String COL_DESCRICAO = "descricao";
    private static final String COL_LATITUDE = "latitude";
    private static final String COL_LONGITUDE = "longitude";

    public PontosDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String sql = "CREATE TABLE " + TABELA_PONTOS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TITULO + " TEXT NOT NULL, "
                + COL_CATEGORIA + " TEXT NOT NULL, "
                + COL_DESCRICAO + " TEXT NOT NULL, "
                + COL_LATITUDE + " REAL NOT NULL, "
                + COL_LONGITUDE + " REAL NOT NULL"
                + ")";
        db.execSQL(sql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABELA_PONTOS);
        onCreate(db);
    }

    public long inserirPonto(String titulo, String categoria, String descricao, double latitude, double longitude) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_TITULO, titulo);
        values.put(COL_CATEGORIA, categoria);
        values.put(COL_DESCRICAO, descricao);
        values.put(COL_LATITUDE, latitude);
        values.put(COL_LONGITUDE, longitude);
        return db.insert(TABELA_PONTOS, null, values);
    }

    public List<PontoAcessibilidade> listarPontos(String categoriaFiltro) {
        List<PontoAcessibilidade> lista = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        String selection = null;
        String[] selectionArgs = null;

        if (categoriaFiltro != null && !CAT_TODOS.equalsIgnoreCase(categoriaFiltro)) {
            selection = COL_CATEGORIA + " = ?";
            selectionArgs = new String[]{categoriaFiltro};
        }

        Cursor cursor = db.query(
                TABELA_PONTOS,
                null,
                selection,
                selectionArgs,
                null,
                null,
                COL_ID + " ASC"
        );

        try {
            while (cursor.moveToNext()) {
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID));
                String titulo = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITULO));
                String categoria = cursor.getString(cursor.getColumnIndexOrThrow(COL_CATEGORIA));
                String descricao = cursor.getString(cursor.getColumnIndexOrThrow(COL_DESCRICAO));
                double lat = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_LATITUDE));
                double lng = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_LONGITUDE));

                lista.add(new PontoAcessibilidade(id, titulo, categoria, descricao, lat, lng));
            }
        } finally {
            cursor.close();
        }

        return lista;
    }
}