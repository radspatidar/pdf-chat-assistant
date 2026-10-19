import os
from contextlib import asynccontextmanager
from typing import Literal
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field, field_validator
from sentence_transformers import SentenceTransformer

MODEL_NAME = "intfloat/multilingual-e5-small"
DIMENSIONS = 384
MAX_SEQ_LENGTH = 512
model = None

@asynccontextmanager
async def lifespan(app: FastAPI):
    global model
    model = SentenceTransformer(MODEL_NAME, device="cpu")
    model.max_seq_length = MAX_SEQ_LENGTH
    yield
    model = None

app = FastAPI(
    title="PDF Chat Embedding Service",
    lifespan=lifespan
)

class EmbeddingRequest(BaseModel):
    texts: list[str] = Field(min_length=1, max_length=64)
    input_type: Literal["passage", "query"] = "passage"

    @field_validator("texts")
    @classmethod
    def validate_texts(cls, v: list[str]) -> list[str]:
        for i, text in enumerate(v):
            if not text or not text.strip():
                raise ValueError(f"Text item at index {i} cannot be empty or blank")
        return v

class TokenCountRequest(BaseModel):
    texts: list[str] = Field(min_length=1, max_length=64)

    @field_validator("texts")
    @classmethod
    def validate_texts(cls, v: list[str]) -> list[str]:
        for i, text in enumerate(v):
            if not text or not text.strip():
                raise ValueError(f"Text item at index {i} cannot be empty or blank")
        return v

@app.get("/health")
def health():
    return {
        "status": "ok",
        "model": MODEL_NAME,
        "dimensions": DIMENSIONS,
        "max_seq_length": MAX_SEQ_LENGTH
    }

@app.post("/v1/count-tokens")
def count_tokens(request: TokenCountRequest):
    global model
    if not model:
        raise HTTPException(status_code=503, detail="Model not loaded yet")
    counts = [len(model.tokenizer.encode(t, add_special_tokens=True)) for t in request.texts]
    return {"counts": counts}

@app.post("/v1/embeddings")
def get_embeddings(request: EmbeddingRequest):
    global model
    if not model:
        raise HTTPException(status_code=503, detail="Model not loaded yet")
    
    # Official E5 model prefixing convention
    prefix = "query: " if request.input_type == "query" else "passage: "
    prefixed_texts = [f"{prefix}{text}" for text in request.texts]
    
    token_counts = [len(model.tokenizer.encode(pt, add_special_tokens=True)) for pt in prefixed_texts]
    embeddings = model.encode(prefixed_texts, normalize_embeddings=True)
    
    return {
        "model": MODEL_NAME,
        "dimensions": DIMENSIONS,
        "data": [
            {
                "object": "embedding",
                "index": i,
                "token_count": token_counts[i],
                "embedding": emb.tolist()
            }
            for i, emb in enumerate(embeddings)
        ]
    }
