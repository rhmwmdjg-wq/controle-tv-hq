package br.ruanp.ircontrol;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private ConsumerIrManager ir;
    private SharedPreferences prefs;
    private TextView status;
    private EditText addrField;

    // Comandos NEC mais comuns em TVs Realtek/Toptech. Se algum nao bater,
    // o modo varredura acha o certo.
    static final int CMD_POWER      = 0x12;
    static final int CMD_VOL_UP     = 0x10;
    static final int CMD_VOL_DOWN   = 0x11;
    static final int CMD_CH_UP      = 0x1A;
    static final int CMD_CH_DOWN    = 0x1E;
    static final int CMD_MUTE       = 0x0D;
    static final int CMD_OK         = 0x44;
    static final int CMD_UP         = 0x40;
    static final int CMD_DOWN       = 0x41;
    static final int CMD_LEFT       = 0x07;
    static final int CMD_RIGHT      = 0x06;
    static final int CMD_BACK       = 0x1C;
    static final int CMD_HOME       = 0x79;
    static final int CMD_MENU       = 0x16;
    static final int CMD_SOURCE     = 0x01;

    private boolean scanning = false;
    private int scanAddr = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        prefs  = getSharedPreferences("ir", Context.MODE_PRIVATE);
        ir     = (ConsumerIrManager) getSystemService(Context.CONSUMER_IR_SERVICE);
        status = findViewById(R.id.status);
        addrField = findViewById(R.id.addr);

        addrField.setText(String.format("%02X", prefs.getInt("addr", 0x00)));

        if (ir == null || !ir.hasIrEmitter()) {
            status.setText("Este aparelho nao tem emissor infravermelho.");
            return;
        }
        status.setText("Emissor IR pronto. Aponte o topo do celular para a TV.");

        bind(R.id.btnPower,  CMD_POWER);
        bind(R.id.btnMute,   CMD_MUTE);
        bind(R.id.btnSource, CMD_SOURCE);
        bind(R.id.btnVolUp,  CMD_VOL_UP);
        bind(R.id.btnVolDn,  CMD_VOL_DOWN);
        bind(R.id.btnChUp,   CMD_CH_UP);
        bind(R.id.btnChDn,   CMD_CH_DOWN);
        bind(R.id.btnUp,     CMD_UP);
        bind(R.id.btnDown,   CMD_DOWN);
        bind(R.id.btnLeft,   CMD_LEFT);
        bind(R.id.btnRight,  CMD_RIGHT);
        bind(R.id.btnOk,     CMD_OK);
        bind(R.id.btnBack,   CMD_BACK);
        bind(R.id.btnHome,   CMD_HOME);
        bind(R.id.btnMenu,   CMD_MENU);

        findViewById(R.id.btnSave).setOnClickListener(v -> {
            try {
                int a = Integer.parseInt(addrField.getText().toString().trim(), 16);
                prefs.edit().putInt("addr", a & 0xFF).apply();
                toast("Endereco salvo: " + String.format("%02X", a & 0xFF));
            } catch (NumberFormatException e) {
                toast("Digite o endereco em hexadecimal, ex: 04");
            }
        });

        findViewById(R.id.btnScan).setOnClickListener(v -> {
            if (scanning) { stopScan(); } else { startScan(); }
        });
    }

    private void bind(int id, int command) {
        Button btn = findViewById(id);
        if (btn != null) btn.setOnClickListener(v -> send(command));
    }

    private int address() { return prefs.getInt("addr", 0x00); }

    private void send(int command) {
        if (ir == null || !ir.hasIrEmitter()) return;
        try {
            ir.transmit(Nec.FREQ, Nec.frame(address(), command));
            status.setText(String.format("Enviado  addr=%02X  cmd=%02X", address(), command));
        } catch (Exception e) {
            status.setText("Falha ao transmitir: " + e.getMessage());
        }
    }

    /**
     * Varredura: envia POWER para cada endereco de 00 a FF, um a cada 400ms.
     * Quando a TV reagir, toque em PARAR: o endereco encontrado fica salvo.
     */
    private void startScan() {
        scanning = true;
        scanAddr = 0;
        ((Button) findViewById(R.id.btnScan)).setText("PARAR (TV reagiu)");
        handler.post(scanStep);
    }

    private void stopScan() {
        scanning = false;
        handler.removeCallbacks(scanStep);
        int found = Math.max(0, scanAddr - 1);
        prefs.edit().putInt("addr", found).apply();
        addrField.setText(String.format("%02X", found));
        ((Button) findViewById(R.id.btnScan)).setText("VARRER ENDERECOS");
        status.setText("Endereco provavel: " + String.format("%02X", found)
                + ". Teste o botao de volume. Se nao for, varra de novo.");
    }

    private final Runnable scanStep = new Runnable() {
        @Override public void run() {
            if (!scanning) return;
            if (scanAddr > 0xFF) {
                scanning = false;
                status.setText("Varredura terminou sem resposta. Veja o README: o protocolo pode nao ser NEC.");
                ((Button) findViewById(R.id.btnScan)).setText("VARRER ENDERECOS");
                return;
            }
            try {
                ir.transmit(Nec.FREQ, Nec.frame(scanAddr, CMD_POWER));
            } catch (Exception ignored) { }
            status.setText(String.format("Testando endereco %02X ...", scanAddr));
            scanAddr++;
            handler.postDelayed(this, 400);
        }
    };

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override protected void onPause() { super.onPause(); if (scanning) stopScan(); }
}
