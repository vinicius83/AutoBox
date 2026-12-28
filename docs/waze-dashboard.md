# Experimento AutoBox e Waze

O Desktop Head Unit 2.0 em 800 × 480 com Android Auto 18.2.664664-release
criou um display lateral chamado `Dashboard` de 304 × 390. Em 28/12/2026,
a marca de calibração e depois um clipe local apareceram ao lado do mapa.
O commit 8a5ba91 preserva o teste com o clipe.

## Reprodução do YouTube no simulador

1. Guarde o APK instalado. A versão experimental usa o mesmo pacote.
2. Compile com `.\gradlew.bat :fermata:packageAutoReleaseUniversalApk -PABI=arm64-v8a -PDASHBOARD_PROBE`.
3. Instale o APK e ative o módulo AutoBox no LSPosed apenas para o Android Auto.
   Inicie uma nova sessão de projeção no simulador.
4. Abra o YouTube no AutoBox e reproduza um vídeo em tela cheia com a opção
   de pausar ao sair desativada. Volte ao painel dividido com o Waze.
5. Confira se a imagem se move e o áudio continua. Teste pausar, retomar e
   voltar ao player. Confira se o cartão original reaparece ao encerrar.

O serviço recebe uma superfície do Android Auto e move a visualização de
tela cheia para uma apresentação de 640 × 360. A janela lateral usa uma
textura 16:9 sem interceptar os toques. O mapa e os controles continuam
a cargo do Android Auto. Use apenas no simulador.

Acompanhe `adb logcat -s AutoBoxDashboard:I`. A conexão da superfície é
independente da reprodução. Procure também por `YouTube attached` e pelo
aumento de `Surface updates` durante o vídeo.

## Retorno

Restaure o escopo anterior no LSPosed, reinstale o APK guardado com
`adb install -r caminho-do-apk` e reinicie a projeção. Para voltar ao
código anterior ao experimento, use `git switch backup/antes-waze` com a
árvore limpa. Compilar sem `-PDASHBOARD_PROBE` desativa a integração.
