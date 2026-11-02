FROM debian:trixie-slim
RUN apt-get update && apt-get upgrade -y && apt-get install -y --no-install-recommends texlive-latex-extra texlive-fonts-recommended texlive-xetex lmodern && rm -rf /var/lib/apt/lists/*
ENV HOME=/tmp TEXMFOUTPUT=/work openin_any=p openout_any=p
WORKDIR /work
USER 65534:65534
