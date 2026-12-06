# language: pt
Funcionalidade: Envio e acompanhamento de vídeos
  Para obter os frames dos meus vídeos
  Como usuário autenticado da FIAP X
  Quero enviar vários vídeos, acompanhar o status e baixar o .zip

  Cenário: Vários vídeos enviados de uma vez entram na fila
    Dado que estou autenticado como "ana@fiapx.com"
    Quando envio os vídeos "aula1.mp4, aula2.mov, aula3.mkv"
    Então 3 vídeos ficam com status "PENDING"
    E 3 eventos de processamento são enfileirados

  Cenário: Acompanhar o processamento até o download
    Dado que estou autenticado como "ana@fiapx.com"
    E enviei o vídeo "palestra.mp4"
    Quando o processador informa que começou a processar "palestra.mp4"
    Então o vídeo "palestra.mp4" aparece na listagem com status "PROCESSING"
    Quando o processador informa que concluiu "palestra.mp4" com 12 frames
    Então o vídeo "palestra.mp4" aparece na listagem com status "COMPLETED"
    E posso baixar o arquivo "palestra_frames.zip"

  Cenário: Falha no processamento
    Dado que estou autenticado como "ana@fiapx.com"
    E enviei o vídeo "corrompido.mp4"
    Quando o processador informa que falhou ao processar "corrompido.mp4" com o motivo "Arquivo de vídeo inválido"
    Então o vídeo "corrompido.mp4" aparece na listagem com status "FAILED"
    E não consigo baixar o vídeo "corrompido.mp4"

  Cenário: Formato não suportado
    Dado que estou autenticado como "ana@fiapx.com"
    Quando envio os vídeos "foto.png"
    Então o envio é recusado
    E 0 eventos de processamento são enfileirados

  Cenário: Um usuário não vê os vídeos de outro
    Dado que o usuário "bruno@fiapx.com" enviou o vídeo "segredo.mp4"
    E que estou autenticado como "ana@fiapx.com"
    Então minha listagem está vazia
