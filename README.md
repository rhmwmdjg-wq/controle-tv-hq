# Controle TV HQ — infravermelho

App Android que transmite comandos **NEC** por infravermelho, feito para a
TV HQ (plataforma Toptech/Zeasn, chip Realtek RTK2853, Android TV 11).

Testado para rodar em celular com emissor IR — Poco X8 Pro.

## Instalar

Baixe o `controle-tv-hq.apk` na aba **Releases** e instale no celular
(precisa permitir "instalar apps de fontes desconhecidas").

## Códigos desta TV (já vêm como padrão)

Descobertos na TV HQ do autor — endereço NEC `0x40`:

| Função | Cmd | Função | Cmd | Função | Cmd |
|---|---|---|---|---|---|
| Liga/Desliga | `0B` | Mudo | `17` | Fonte | `01` |
| Volume + | `13` | Volume − | `12` | Canal + | `1A` |
| Canal − | `1E` | Cima | `2B` | Baixo | `2C` |
| Esquerda | `2D` | Direita | `2E` | OK | `2F` |
| Voltar | `30` | Home | `0A` | Menu | `16` |

Em outra TV, use as varreduras descritas abaixo (botão **AJUSTES**).

## Outra TV — descobrir o endereço

O protocolo NEC identifica cada aparelho por um **endereço** de 1 byte.
O da sua TV é desconhecido, então o app descobre sozinho:

1. Aponte o topo do celular para a TV, a até 3 metros
2. Ajuste o **intervalo da varredura** na barra (400 ms a 3 s por endereço).
   Mais lento dá tempo de perceber a reação da TV
3. Toque em **VARRER ENDEREÇOS**
4. Quando a TV reagir, toque em **PARAR**
5. Abre o painel de **revisão manual**: volte um endereço por vez com
   **◀ ANTERIOR**, toque em **TESTAR** e veja se a TV responde
6. Achou? Toque em **USAR ESTE ENDEREÇO**

O painel mostra quantos endereços você já voltou desde o ponto de parada,
então não tem como se perder mesmo que a reação da TV demore.

## Segundo passo — descobrir o comando de cada botão

Achado o endereço, cada função ainda tem o seu próprio byte de comando.
Os valores que vêm no app são palpites de TVs Realtek parecidas e podem
não servir. Para corrigir:

1. Escolha a função em **Botão a configurar** (VOLUME +, MENU, OK...)
2. Toque em **2. DESCOBRIR COMANDO DO BOTÃO** — o app percorre os 256
   comandos possíveis no endereço já salvo
3. Quando a TV fizer a ação desejada, toque em **PARAR**
4. Volte um a um com **◀ ANTERIOR** e **TESTAR** até confirmar
5. Toque em **USAR ESTE** — o código fica gravado naquele botão

Cada botão do controle mostra o código atual embaixo do nome.

Durante a varredura de comandos a TV vai reagir de tudo quanto é jeito:
trocar de canal, abrir menus, mudar a fonte. É esperado. Feche os menus
depois e siga.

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
