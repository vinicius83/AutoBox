# Experimento AutoBox e Waze

No Desktop Head Unit 2.0 em 800 × 480, com Android Auto 18.2.664664-release,
o Waze apareceu à esquerda e o YouTube Music no cartão inferior direito.
O processo de projeção criou um display virtual chamado `Dashboard` de
304 × 390. A área lateral observada começa em (486, 10) e o cartão de
mídia em (486, 211). Em 28/12/2026, com o módulo AutoBox ativo apenas
no Android Auto, o simulador mostrou a marca em (494, 218), sobre o cartão
do YouTube Music. Após dez segundos ela desapareceu. O mapa do Waze
permaneceu visível. O teste confirma a sobreposição de texto nessa área.
A reprodução de vídeo e a interação por toque ainda precisam de testes.

## Calibração no simulador

1. Guarde o APK instalado. A versão experimental usa o mesmo pacote.
2. Compile com `.\gradlew.bat :fermata:packageAutoReleaseUniversalApk -PABI=arm64-v8a -PDASHBOARD_PROBE`.
3. Com o APK de teste instalado e o módulo ativo no escopo do Android Auto,
   inicie uma nova sessão do processo de projeção e abra o painel dividido.
4. Acompanhe `adb logcat -s AutoBoxDashboard:I`. O teste procura a janela
   e o display chamados `Dashboard`. Na resolução medida, a marca
   “AutoBox • teste” deve aparecer por dez segundos no canto superior
   esquerdo do cartão inferior. Confira se o mapa permanece livre.

A marca não recebe toques. O teste não transmite vídeo nem seleciona
um aplicativo de mídia. A resolução também pode coincidir com a de uma
central física. Use a versão de teste apenas no simulador.

## Retorno

Reinstale o APK guardado com `adb install -r caminho-do-apk` e reinicie
o processo de projeção para recarregar o módulo. Para voltar ao código
anterior ao experimento, use `git switch backup/antes-waze` com a árvore
limpa. Compilar sem `-PDASHBOARD_PROBE` também desativa a marca.
