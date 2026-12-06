#!/bin/sh
# Dublê do ffmpeg para os testes. Decide o comportamento pelo CONTEÚDO do vídeo de entrada:
#   "corrompido" -> sai com erro, como o ffmpeg faz com um arquivo inválido
#   "vazio"      -> termina com sucesso sem gerar frames
#   "lento"      -> demora mais que o timeout configurado no teste
#   qualquer outro conteúdo -> gera 3 frames
input=""
previous=""
for arg in "$@"; do
	if [ "$previous" = "-i" ]; then input="$arg"; fi
	previous="$arg"
	output="$arg"
done
content=$(cat "$input")
case "$content" in
	*corrompido*) echo "moov atom not found" ; echo "$input: Invalid data found when processing input"; exit 1 ;;
	*vazio*) exit 0 ;;
	*lento*) sleep 5; exit 0 ;;
esac
dir=$(dirname "$output")
for i in 0001 0002 0003; do printf 'png-%s' "$i" > "$dir/frame_$i.png"; done
