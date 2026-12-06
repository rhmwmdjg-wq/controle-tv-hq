# Controle TV HQ — infravermelho

App Android que transmite comandos **NEC** por infravermelho, feito para a
TV HQ (plataforma Toptech/Zeasn, chip Realtek RTK2853, Android TV 11).

Testado para rodar em celular com emissor IR — Poco X8 Pro.

## Instalar

Baixe o `controle-tv-hq.apk` na aba **Releases** e instale no celular
(precisa permitir "instalar apps de fontes desconhecidas").

## Primeiro uso — descobrir o endereço da TV

O protocolo NEC identifica cada aparelho por um **endereço** de 1 byte.
O da sua TV é desconhecido, então o app descobre sozinho:

1. Aponte o topo do celular para a TV, a até 3 metros
2. Toque em **VARRER ENDEREÇOS**
3. O app envia o comando de ligar/desligar para cada endereço, um a cada 0,4s
4. **No instante em que a TV reagir**, toque em **PARAR**
5. O endereço fica salvo; teste o botão de volume para confirmar

A varredura completa leva cerca de 100 segundos (256 endereços).

## Se a varredura não achar nada

A TV pode usar outro protocolo além do NEC (RC5, RC6 ou NEC estendido).
Nesse caso, extraia os códigos reais da própria TV por ADB:

```
adb connect <ip-da-tv>:5555
adb shell ls /system/usr/keylayout/
adb shell cat /system/usr/keylayout/Vendor_0000_Product_0000.kl
adb shell getprop | grep -i "ir\|nec\|rc"
```

Os arquivos `.kl` mapeiam o scancode de cada tecla, que no NEC corresponde
ao byte de comando. Com eles, ajuste as constantes `CMD_*` em `MainActivity.java`.

## Ajustar comandos

Os comandos são constantes no topo de
`app/src/main/java/br/ruanp/ircontrol/MainActivity.java`:

```java
static final int CMD_POWER = 0x12;
static final int CMD_VOL_UP = 0x10;
```

Mude o valor, faça commit, e o GitHub Actions gera um APK novo automaticamente.

## Compilar localmente

```
gradle assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/`.
