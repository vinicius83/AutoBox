# Alterações do AutoBox

## 2026-12-27 — AutoBox 0.1.6 (preview)

- Correção da abertura do player e do espelhamento pela central com serviços de projeção internos.
- Acesso ao seletor de aplicativos quando o espelhamento já está ativo.
- Restauração da rotação original do telefone ao finalizar o espelhamento.

## 2026-12-27 — AutoBox 0.1.5 (preview)

- Detecção automática de aplicativos iniciáveis instalados, com busca e chaves de visibilidade na central.
- Atalhos ativos ordenáveis, aplicativos ocultos disponíveis para ativação e preservação das escolhas anteriores.

## 2026-12-27 — AutoBox 0.1.4 (preview)

- Adição de atalhos personalizados de aplicativos instalados, com busca, remoção, ordenação e escolha ao iniciar.

## 2026-12-27 — AutoBox 0.1.3 (preview)

- Diagnóstico de root explica como autorizar o AutoBox no Magisk, aguarda a confirmação e oferece acesso direto ao gerenciador quando disponível.

## 2026-12-27 — AutoBox 0.1.2 (preview)

- Painel de configuração no celular com quatro abas e diagnóstico de conexão, permissões e dependências.
- Personalização dos atalhos da central, ordem, tema, colunas, tamanho e inicialização.
- Preferências do player, YouTube e espelhamento aplicadas à próxima sessão.
- Consulta manual de atualizações pelas releases do AutoBox.

## 2026-12-27 — AutoBox 0.1.1 (preview)

- Atalhos para Prime Video, Globoplay, Paramount+, Universal+ e Pluto TV.
- Botão Espelhar apps para acessar os aplicativos iniciáveis instalados no telefone.
- Lista de aplicativos do Mirror com abertura direta, sem exigir seleção prévia de favoritos.

## 2026-12-26 — AutoBox 0.1.0 (preview)

O projeto é uma versão modificada do [Fermata Media Player v2.0.3](https://github.com/AndreyPavlenko/Fermata/releases/tag/v2.0.3), commit `e7e95d178dbf74995e215e01cb607668a9a0ca0f`. As modificações são disponibilizadas sob a GNU GPL v3, juntamente com o código-fonte original. Os direitos autorais existentes e os créditos dos autores originais permanecem válidos.

- Nova identidade AutoBox, com ícone próprio e identificador Android independente.
- Verificação de atualizações do upstream desabilitada na edição AutoBox. As atualizações são obtidas pelas Releases deste fork.
- Tela inicial de atalhos para serviços de streaming, com ajuste de colunas e rolagem em janelas menores.
- Serviço de projeção integrado ao menu principal, com ocultação das entradas adicionais na edição AutoBox.
- Tratamento da espera por permissões no espelhamento, limite de tempo de 90 segundos e confirmação explícita da captura pelo usuário.
- Tratamento de falhas ao iniciar a projeção e tela de erro no lugar de repetição indefinida.
- Controles do player ocultos ao iniciar vídeo na central, com alternância por toque.
- Configuração de compilação dedicada ao web/YouTube e ExoPlayer; demais complementos retidos no código-fonte.
- Ajuste de caminhos do NDK no CMake para builds em Windows e macOS, além de Linux.

**Validação:** compilação e assinatura do APK, inspeção do manifesto e teste de instalação da edição anterior no Galaxy M52. A reprodução e a integração da edição AutoBox com a central física ainda precisam de teste.
