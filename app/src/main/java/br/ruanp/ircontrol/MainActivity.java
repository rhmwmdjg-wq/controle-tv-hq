package br.ruanp.ircontrol;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private ConsumerIrManager ir;
    private SharedPreferences prefs;
    private TextView status, reviewLabel, speedLabel;
    private EditText addrField;
    private View reviewPanel;
    private Button btnScan;
    private SeekBar speedBar;

    // Comandos NEC comuns em TVs Realtek/Toptech
    static final int CMD_POWER    = 0x12;
    static final int CMD_VOL_UP   = 0x10;
    static final int CMD_VOL_DOWN = 0x11;
    static final int CMD_CH_UP    = 0x1A;
    static final int CMD_CH_DOWN  = 0x1E;
    static final int CMD_MUTE     = 0x0D;
    static final int CMD_OK       = 0x44;
    static final int CMD_UP       = 0x40;
    static final int CMD_DOWN     = 0x41;
    static final int CMD_LEFT     = 0x07;
    static final int CMD_RIGHT    = 0x06;
    static final int CMD_BACK     = 0x1C;
    static final int CMD_HOME     = 0x79;
    static final int CMD_MENU     = 0x16;
    static final int CMD_SOURCE   = 0x01;

    private boolean scanning = false;
    private int scanAddr = 0;      // proximo endereco a testar na varredura
    private int reviewAddr = 0;    // endereco em revisao manual
    private int stopAddr = 0;      // ultimo endereco enviado antes de parar
    private int intervalMs = 900;

    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("ir", Context.MODE_PRIVATE);
        ir    = (ConsumerIrManager) getSystemService(Context.CONSUMER_IR_SERVICE);

        status      = findViewById(R.id.status);
        addrField   = findViewById(R.id.addr);
        reviewPanel = findViewById(R.id.reviewPanel);
        reviewLabel = findViewById(R.id.reviewLabel);
        speedLabel  = findViewById(R.id.speedLabel);
        btnScan     = findViewById(R.id.btnScan);
        speedBar    = findViewById(R.id.speedBar);

        addrField.setText(hex(prefs.getInt("addr", 0x00)));

        intervalMs = prefs.getInt("interval", 900);
        speedBar.setMax(26);                       // 400ms .. 3000ms, passo de 100
        speedBar.setProgress((intervalMs - 400) / 100);
        updateSpeedLabel();
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                intervalMs = 400 + p * 100;
                prefs.edit().putInt("interval", intervalMs).apply();
                updateSpeedLabel();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });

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
                int a = Integer.parseInt(addrField.getText().toString().trim(), 16) & 0xFF;
                prefs.edit().putInt("addr", a).apply();
                toast("Endereco salvo: " + hex(a));
            } catch (NumberFormatException e) {
                toast("Digite em hexadecimal, ex: 04");
            }
        });

        btnScan.setOnClickListener(v -> { if (scanning) stopScan(); else startScan(); });

        // --- revisao manual, um endereco por vez ---
        findViewById(R.id.btnPrev).setOnClickListener(v -> stepReview(-1));
        findViewById(R.id.btnNext).setOnClickListener(v -> stepReview(+1));
        findViewById(R.id.btnTest).setOnClickListener(v -> testReview());
        findViewById(R.id.btnKeep).setOnClickListener(v -> {
            prefs.edit().putInt("addr", reviewAddr).apply();
            addrField.setText(hex(reviewAddr));
            reviewPanel.setVisibility(View.GONE);
            status.setText("Endereco " + hex(reviewAddr) + " salvo. Teste os botoes abaixo.");
            toast("Endereco " + hex(reviewAddr) + " salvo");
        });
    }

    private void updateSpeedLabel() {
        speedLabel.setText("Intervalo da varredura: " + intervalMs + " ms"
                + "  (volta completa: " + (256 * intervalMs / 1000) + "s)");
    }

    private void bind(int id, int command) {
        Button btn = findViewById(id);
        if (btn != null) btn.setOnClickListener(v -> send(command));
    }

    private int address() { return prefs.getInt("addr", 0x00); }

    private static String hex(int v) { return String.format("%02X", v & 0xFF); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void send(int command) {
        if (ir == null || !ir.hasIrEmitter()) return;
        transmit(address(), command);
        status.setText("Enviado  addr=" + hex(address()) + "  cmd=" + hex(command));
    }

    private void transmit(int addr, int cmd) {
        try {
            ir.transmit(Nec.FREQ, Nec.frame(addr, cmd));
        } catch (Exception e) {
            status.setText("Falha ao transmitir: " + e.getMessage());
        }
    }

    // ---------------- varredura ----------------

    private void startScan() {
        scanning = true;
        scanAddr = 0;
        reviewPanel.setVisibility(View.GONE);
        btnScan.setText("PARAR (a TV reagiu)");
        handler.post(scanStep);
    }

    /**
     * Ao parar, entra no modo de revisao comecando pelo ultimo endereco
     * enviado e permitindo voltar um a um, testando manualmente.
     */
    private void stopScan() {
        scanning = false;
        handler.removeCallbacks(scanStep);
        btnScan.setText("VARRER ENDERECOS");

        stopAddr   = Math.max(0, scanAddr - 1);
        reviewAddr = stopAddr;

        reviewPanel.setVisibility(View.VISIBLE);
        refreshReviewLabel();
        status.setText("Varredura parada em " + hex(stopAddr)
                + ". Use ANTERIOR e TESTAR para achar o endereco exato.");
    }

    private final Runnable scanStep = new Runnable() {
        @Override public void run() {
            if (!scanning) return;
            if (scanAddr > 0xFF) {
                scanning = false;
                btnScan.setText("VARRER ENDERECOS");
                status.setText("Varredura terminou sem resposta. A TV pode nao usar NEC puro - veja o README.");
                return;
            }
            transmit(scanAddr, CMD_POWER);
            status.setText("Testando endereco " + hex(scanAddr) + " ...");
            scanAddr++;
            handler.postDelayed(this, intervalMs);
        }
    };

    // ---------------- revisao manual ----------------

    private void stepReview(int delta) {
        reviewAddr = (reviewAddr + delta) & 0xFF;
        refreshReviewLabel();
    }

    private void testReview() {
        transmit(reviewAddr, CMD_POWER);
        status.setText("Testado endereco " + hex(reviewAddr)
                + ". A TV reagiu? Toque em USAR ESTE.");
    }

    private void refreshReviewLabel() {
        int back = (stopAddr - reviewAddr + 256) % 256;
        reviewLabel.setText("Endereco em teste: " + hex(reviewAddr)
                + (back == 0 ? "   (onde voce parou)" : "   (" + back + " atras do ponto de parada)"));
    }

    @Override protected void onPause() {
        super.onPause();
        if (scanning) { scanning = false; handler.removeCallbacks(scanStep); btnScan.setText("VARRER ENDERECOS"); }
    }
}
