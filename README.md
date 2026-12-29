# Modello per la lettura degli scontrini

Quattrino per Android scarica da qui, solo su richiesta, i due file che servono a leggere uno scontrino sul telefono. **Non eliminare questo ramo**: le versioni pubblicate dell'app usano l'indirizzo di questo commit.

- `v6-det.onnx`: trova le scritte
- `v6-rec.onnx`: le legge

Sono i modelli PP-OCRv6 "small" di [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR), nella versione ONNX distribuita con [RapidOCR](https://github.com/RapidAI/RapidOCR) 3.10.1, senza modifiche. Licenza Apache 2.0 (vedi `LICENSE`).
