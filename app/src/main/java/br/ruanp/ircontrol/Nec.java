package br.ruanp.ircontrol;

import java.util.ArrayList;
import java.util.List;

/**
 * Gerador de pulsos do protocolo NEC, usado pela maioria das TVs Android
 * com chip Realtek / plataforma Toptech-Zeasn.
 *
 * Quadro NEC: 9000us marca + 4500us espaco, depois 32 bits
 * (endereco, endereco invertido, comando, comando invertido),
 * cada bit = 560us de marca + 560us (zero) ou 1690us (um) de espaco,
 * terminando com 560us de marca.
 *
 * O array devolvido alterna marca/espaco em microssegundos, que e o
 * formato que ConsumerIrManager.transmit() espera.
 */
public final class Nec {

    public static final int FREQ = 38000;

    private static final int HDR_MARK   = 9000;
    private static final int HDR_SPACE  = 4500;
    private static final int BIT_MARK   = 560;
    private static final int ONE_SPACE  = 1690;
    private static final int ZERO_SPACE = 560;

    private Nec() {}

    /** Quadro NEC padrao: endereco e comando com seus complementos. */
    public static int[] frame(int address, int command) {
        int a  = address & 0xFF;
        int c  = command & 0xFF;
        return build((a) | ((~a & 0xFF) << 8) | (c << 16) | ((~c & 0xFF) << 24));
    }

    /** NEC estendido: endereco de 16 bits, sem complemento. */
    public static int[] frameExtended(int address16, int command) {
        int c = command & 0xFF;
        return build((address16 & 0xFFFF) | (c << 16) | ((~c & 0xFF) << 24));
    }

    private static int[] build(int payload) {
        List<Integer> p = new ArrayList<>(68);
        p.add(HDR_MARK);
        p.add(HDR_SPACE);
        for (int i = 0; i < 32; i++) {
            p.add(BIT_MARK);
            p.add(((payload >> i) & 1) == 1 ? ONE_SPACE : ZERO_SPACE);
        }
        p.add(BIT_MARK);

        int[] out = new int[p.size()];
        for (int i = 0; i < out.length; i++) out[i] = p.get(i);
        return out;
    }
}
