# AutoBox

AutoBox é uma versão modificada do [Fermata Media Player](https://github.com/AndreyPavlenko/Fermata), criada para facilitar o acesso a mídia em uma central Android Auto. Esta é uma versão experimental e gratuita.

## Recursos

- Painel no celular com quatro abas: Início, Aplicativos, Configurações e Sobre.
- Diagnóstico de conexão, permissões e verificação manual de root, Zygisk e LSPosed.
- Detecção automática de aplicativos instalados e escolha dos atalhos ativos na central. Busca, ordenação, tema, colunas, tamanho dos cartões e tela inicial configuráveis.
- Configurações de controles de vídeo, qualidade e retomada do YouTube, brilho e orientação do espelhamento.
- Consulta de novas versões nas Releases do GitHub.

- Menu inicial com atalhos grandes para YouTube, Netflix, Prime Video, Disney+, HBO Max, Globoplay, Paramount+, Crunchyroll, Universal+, Pluto TV e player.
- Botão **Espelhar apps** para abrir o seletor de aplicativos instalados e espelhar a tela após confirmar a captura.
- Layout responsivo para telas inteiras e painéis estreitos.
- Controles do player de vídeo que aparecem ou somem com um toque na imagem.
- Fluxo de espelhamento com tratamento de permissões, erros e tempo limite.
- Uma entrada principal no Android Auto. Os serviços internos permanecem disponíveis ao aplicativo.

O YouTube utiliza o player web herdado do Fermata. Os demais atalhos abrem aplicativos instalados no telefone após a autorização de captura de tela. A compatibilidade com cada serviço, o DRM e o layout da central dependem do dispositivo. A reprodução de vídeo deve ser utilizada com o veículo estacionado.

## Status

Versão de pré-lançamento baseada no Fermata 2.0.3. A edição 0.1.6 foi testada no Galaxy M52 com o simulador oficial Desktop Head Unit do Android Auto (800 × 480). Foram confirmados o menu, atalhos personalizados, reprodução de vídeo no YouTube, controles de toque e abertura do Netflix e de outros aplicativos espelhados. A reprodução de conteúdo protegido por DRM e a central física ainda precisam de validação. A instalação de aplicativos de streaming não inclui suas assinaturas.

## Pré-requisitos para usar com Android Auto

O ambiente usado como referência foi um **Samsung Galaxy M52 5G (SM-M526B), Android 13 original, ARM64**, conectado por USB a uma central Nissan Kicks 2024 com Android Auto. Outros modelos e versões de Android ainda precisam de validação.

1. Um smartphone com Android 13 ou superior compatível com o APK ARM64 e o Android Auto, uma central compatível e um cabo USB de dados.
2. Android Auto atualizado pela Play Store.
3. Bootloader desbloqueado e root configurado com [Magisk](https://github.com/topjohnwu/Magisk). Siga as [instruções oficiais de instalação](https://topjohnwu.github.io/Magisk/install.html) adequadas ao seu modelo.
4. Zygisk habilitado nas configurações do Magisk.
5. Módulo [LSPosed](https://github.com/LSPosed/LSPosed) instalado e ativo. A configuração de referência usou Magisk 31.1 e LSPosed 2.2.3.
6. APK AutoBox instalado a partir das [Releases](https://github.com/vinicius83/AutoBox/releases). No gerenciador do LSPosed, ative o módulo AutoBox e selecione Android Auto como escopo. Reinicie o celular e confira se AutoBox aparece em **Android Auto → Personalizar acesso rápido**.
7. Instale os aplicativos de streaming desejados pela loja oficial. Ao iniciar o espelhamento, conceda as permissões solicitadas e confirme o compartilhamento de tela. Para controle por toque, o serviço de acessibilidade ou uma autorização de superusuário ao AutoBox pode ser necessário, conforme a versão do aparelho.

### Autorização de superusuário do AutoBox

No painel do celular, toque em **Verificar root, Zygisk e LSPosed** e permita a solicitação do Magisk. Se o acesso for negado, use **Abrir Magisk**, vá à aba **SuperUsuário** e habilite AutoBox caso esteja listado. Volte ao AutoBox e repita a verificação.

### Desbloqueio e root

Faça backup antes de desbloquear o bootloader. Em aparelhos Samsung, o desbloqueio normalmente exige ativar as opções do desenvolvedor e o desbloqueio de OEM, remover contas para evitar o bloqueio FRP, confirmar o desbloqueio no modo Download e formatar o aparelho. Use somente o firmware correto para o modelo e a revisão do bootloader. O procedimento de instalação do Magisk também pode exigir uma nova formatação.

O root em aparelhos Samsung pode alterar permanentemente o indicador de garantia Knox e afetar o Samsung Pay, a Pasta Segura e a disponibilidade de aplicativos de streaming. Consulte a documentação do fabricante e do Magisk antes de alterar o sistema. A tela de vídeo na central deve ser utilizada com o veículo estacionado.

Para visualizar o conceito da interface no computador, abra [docs/preview.html](docs/preview.html) localmente no navegador. A prévia é uma simulação visual e não reproduz vídeos.

## Código-fonte e compilação

A versão AutoBox é a configuração padrão do projeto. Requisitos: JDK 21, Android SDK Platform 36, Build Tools 36 e o Gradle Wrapper fornecido pelo repositório.

No Windows:

```powershell
$env:ANDROID_HOME = 'C:\Android\Sdk'
$env:JAVA_HOME = 'C:\Java\jdk-21'
$env:NO_GS = 'true'
.\gradlew.bat :fermata:packageAutoReleaseUniversalApk -PABI=arm64-v8a
```

No Linux/macOS:

```bash
export ANDROID_HOME=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk-21
export NO_GS=true
./gradlew :fermata:packageAutoReleaseUniversalApk -PABI=arm64-v8a
```

O APK universal fica em `fermata/build/outputs/apk_from_bundle/autoRelease/`. A edição AutoBox inclui os módulos web/YouTube e ExoPlayer; o código dos complementos opcionais do upstream permanece no repositório. Use `-PFERMATA_FULL_BUILD` para incluir os complementos originais.

As atualizações do AutoBox são disponibilizadas pelas Releases deste repositório.

Para distribuir uma compilação própria, configure um arquivo `local.properties` com `storeFile`, `storePassword`, `keyAlias` e `keyPassword`, apontando para sua chave de assinatura. O arquivo e a chave ficam fora do Git. A chave padrão do upstream serve apenas para compilações de desenvolvimento.

## Licença e créditos

AutoBox é distribuído sob a **GNU General Public License, versão 3** ([LICENSE](LICENSE)). O autor do projeto original é Andrey Pavlenko e demais contribuidores do Fermata. A documentação original foi preservada em [README.upstream.md](README.upstream.md). O histórico Git e os avisos de direitos autorais do código foram mantidos.

As alterações deste fork estão descritas em [CHANGELOG.md](CHANGELOG.md). O código-fonte correspondente aos APKs publicados fica neste repositório, identificado pela tag de cada versão. AutoBox é um projeto independente e não é afiliado ao Fermata, Google, Nissan ou aos serviços de streaming citados. Os nomes de terceiros identificam aplicativos compatíveis ou que precisam ser testados.
