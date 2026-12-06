package br.ruanp.ircontrol;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    /** Cada funcao do controle: id do botao, rotulo e palpite inicial de comando. */
    static final class Fn {
        final int viewId; final String key; final String label; final int fallback;
        Fn(int viewId, String key, String label, int fallback) {
            this.viewId = viewId; this.key = key; this.label = label; this.fallback = fallback;
        }
    }

    private final Fn[] FNS = new Fn[] {
        new Fn(R.id.btnPower,  "power",  "LIGA/DESLIGA", 0x0B),
        new Fn(R.id.btnMute,   "mute",   "MUDO",         0x17),
        new Fn(R.id.btnSource, "source", "FONTE",        0x01),
        new Fn(R.id.btnVolUp,  "volup",  "VOLUME +",     0x13),
        new Fn(R.id.btnVolDn,  "voldn",  "VOLUME -",     0x12),
        new Fn(R.id.btnChUp,   "chup",   "CANAL +",      0x1A),
        new Fn(R.id.btnChDn,   "chdn",   "CANAL -",      0x1E),
        new Fn(R.id.btnUp,     "up",     "CIMA",         0x2B),
        new Fn(R.id.btnDown,   "down",   "BAIXO",        0x2C),
        new Fn(R.id.btnLeft,   "left",   "ESQUERDA",     0x2D),
        new Fn(R.id.btnRight,  "right",  "DIREITA",      0x2E),
        new Fn(R.id.btnOk,     "ok",     "OK",           0x2F),
        new Fn(R.id.btnBack,   "back",   "VOLTAR",       0x30),
        new Fn(R.id.btnHome,   "home",   "HOME",         0x0A),
        new Fn(R.id.btnMenu,   "menu",   "MENU",         0x16),
    };

    private static final int MODE_NONE = 0, MODE_ADDR = 1, MODE_CMD = 2;

    private ConsumerIrManager ir;
    private SharedPreferences prefs;
    private TextView status, reviewLabel, speedLabel, reviewHint, codesLabel;
    private View configPanel;
    private EditText addrField;
    private View reviewPanel;
    private Button btnScan, btnScanCmd;
    private SeekBar speedBar;
    private Spinner fnSpinner;

    private int mode = MODE_NONE;
    private boolean running = false;
    private int cursor = 0;      // proximo valor a enviar
    private int reviewVal = 0;   // valor em revisao manual
    private int stopVal = 0;     // ultimo valor enviado antes de parar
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
        reviewHint  = findViewById(R.id.reviewHint);
        speedLabel  = findViewById(R.id.speedLabel);
        btnScan     = findViewById(R.id.btnScan);
        btnScanCmd  = findViewById(R.id.btnScanCmd);
        speedBar    = findViewById(R.id.speedBar);
        fnSpinner   = findViewById(R.id.fnSpinner);
        codesLabel  = findViewById(R.id.codesLabel);
        configPanel = findViewById(R.id.configPanel);

        findViewById(R.id.btnConfig).setOnClickListener(v -> {
            boolean open = configPanel.getVisibility() == View.VISIBLE;
            configPanel.setVisibility(open ? View.GONE : View.VISIBLE);
            if (!open) refreshButtonLabels();
        });

        String[] labels = new String[FNS.length];
        for (int i = 0; i < FNS.length; i++) labels[i] = FNS[i].label;
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        fnSpinner.setAdapter(ad);

        addrField.setText(hex(address()));

        intervalMs = prefs.getInt("interval", 900);
        speedBar.setMax(26);
        speedBar.setProgress(Math.max(0, (intervalMs - 400) / 100));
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
        status.setText("Aponte o topo do celular para a TV");

        for (Fn f : FNS) {
            Button btn = findViewById(f.viewId);
            if (btn != null) btn.setOnClickListener(v -> send(f));
        }
        refreshButtonLabels();

        findViewById(R.id.btnSave).setOnClickListener(v -> {
            try {
                int a = Integer.parseInt(addrField.getText().toString().trim(), 16) & 0xFF;
                prefs.edit().putInt("addr", a).apply();
                toast("Endereco salvo: " + hex(a));
            } catch (NumberFormatException e) {
                toast("Digite em hexadecimal, ex: 04");
            }
        });

        btnScan.setOnClickListener(v -> {
            if (running && mode == MODE_ADDR) stop(); else start(MODE_ADDR);
        });
        btnScanCmd.setOnClickListener(v -> {
            if (running && mode == MODE_CMD) stop(); else start(MODE_CMD);
        });

        findViewById(R.id.btnPrev).setOnClickListener(v -> step(-1));
        findViewById(R.id.btnNext).setOnClickListener(v -> step(+1));
        findViewById(R.id.btnTest).setOnClickListener(v -> testCurrent());
        findViewById(R.id.btnKeep).setOnClickListener(v -> keepCurrent());
    }

    // ---------------- envio ----------------

    private int address() { return prefs.getInt("addr", 0x40); }

    private int cmdOf(Fn f) { return prefs.getInt("cmd_" + f.key, f.fallback); }

    private static String hex(int v) { return String.format("%02X", v & 0xFF); }

    private void send(Fn f) {
        transmit(address(), cmdOf(f));
        status.setText(f.label + "   " + hex(address()) + ":" + hex(cmdOf(f)));
    }

    private void transmit(int addr, int cmd) {
        if (ir == null || !ir.hasIrEmitter()) return;
        try {
            ir.transmit(Nec.FREQ, Nec.frame(addr, cmd));
        } catch (Exception e) {
            status.setText("Falha ao transmitir: " + e.getMessage());
        }
    }

    /** Lista os codigos atuais dentro do painel de ajustes. */
    private void refreshButtonLabels() {
        StringBuilder sb = new StringBuilder("Endereco " + hex(address()) + "   |   ");
        for (int i = 0; i < FNS.length; i++) {
            sb.append(FNS[i].label).append(' ').append(hex(cmdOf(FNS[i])));
            if (i < FNS.length - 1) sb.append("  ·  ");
        }
        if (codesLabel != null) codesLabel.setText(sb.toString());
    }

    private Fn selectedFn() {
        int i = fnSpinner.getSelectedItemPosition();
        return FNS[Math.max(0, Math.min(i, FNS.length - 1))];
    }

    // ---------------- varredura ----------------

    private void start(int which) {
        mode = which;
        running = true;
        cursor = 0;
        reviewPanel.setVisibility(View.GONE);
        if (which == MODE_ADDR) {
            btnScan.setText("PARAR (a TV reagiu)");
            btnScanCmd.setEnabled(false);
            status.setText("Varrendo enderecos com o comando de ligar...");
        } else {
            btnScanCmd.setText("PARAR (a TV reagiu)");
            btnScan.setEnabled(false);
            status.setText("Varrendo comandos de " + selectedFn().label
                    + " no endereco " + hex(address()) + "...");
        }
        handler.post(step);
    }

    private void stop() {
        running = false;
        handler.removeCallbacks(step);
        btnScan.setText("1. VARRER ENDERECOS");
        btnScanCmd.setText("2. DESCOBRIR COMANDO DO BOTAO");
        btnScan.setEnabled(true);
        btnScanCmd.setEnabled(true);

        stopVal   = Math.max(0, cursor - 1);
        reviewVal = stopVal;

        reviewPanel.setVisibility(View.VISIBLE);
        reviewHint.setText(mode == MODE_ADDR
                ? "Testando ENDERECOS. Quando a TV reagir, toque em USAR ESTE."
                : "Testando COMANDOS para " + selectedFn().label
                  + ". Quando a TV fizer a acao certa, toque em USAR ESTE.");
        refreshReviewLabel();
        status.setText("Parado em " + hex(stopVal) + ". Use ANTERIOR e TESTAR.");
    }

    private final Runnable step = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (cursor > 0xFF) {
                running = false;
                btnScan.setText("1. VARRER ENDERECOS");
                btnScanCmd.setText("2. DESCOBRIR COMANDO DO BOTAO");
                btnScan.setEnabled(true);
                btnScanCmd.setEnabled(true);
                status.setText("Varredura terminou sem resposta. Veja o README.");
                return;
            }
            if (mode == MODE_ADDR) {
                transmit(cursor, FNS[0].fallback);
                status.setText("Testando endereco " + hex(cursor) + " ...");
            } else {
                transmit(address(), cursor);
                status.setText("Testando comando " + hex(cursor) + " ...");
            }
            cursor++;
            handler.postDelayed(this, intervalMs);
        }
    };

    // ---------------- revisao manual ----------------

    private void step(int delta) {
        reviewVal = (reviewVal + delta) & 0xFF;
        refreshReviewLabel();
    }

    private void testCurrent() {
        if (mode == MODE_ADDR) transmit(reviewVal, FNS[0].fallback);
        else                   transmit(address(), reviewVal);
        status.setText("Testado " + hex(reviewVal) + ". A TV reagiu? Toque em USAR ESTE.");
    }

    private void keepCurrent() {
        if (mode == MODE_ADDR) {
            prefs.edit().putInt("addr", reviewVal).apply();
            addrField.setText(hex(reviewVal));
            refreshButtonLabels();
            status.setText("Endereco " + hex(reviewVal) + " salvo");
            toast("Endereco " + hex(reviewVal) + " salvo");
        } else {
            Fn f = selectedFn();
            prefs.edit().putInt("cmd_" + f.key, reviewVal).apply();
            refreshButtonLabels();
            status.setText(f.label + " = comando " + hex(reviewVal) + ", salvo.");
            toast(f.label + " salvo em " + hex(reviewVal));
        }
        reviewPanel.setVisibility(View.GONE);
        mode = MODE_NONE;
    }

    private void refreshReviewLabel() {
        int back = (stopVal - reviewVal + 256) % 256;
        reviewLabel.setText((mode == MODE_ADDR ? "Endereco" : "Comando") + " em teste: " + hex(reviewVal)
                + (back == 0 ? "   (onde voce parou)" : "   (" + back + " atras)"));
    }

    private void updateSpeedLabel() {
        speedLabel.setText("Intervalo da varredura: " + intervalMs + " ms"
                + "   (volta completa: " + (256 * intervalMs / 1000) + "s)");
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override protected void onPause() {
        super.onPause();
        if (running) { running = false; handler.removeCallbacks(step); }
    }
}
