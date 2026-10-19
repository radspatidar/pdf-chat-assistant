import sys
import json
import httpx

BASE_URL = "http://127.0.0.1:8001"

def print_separator(title: str):
    print("\n" + "=" * 60)
    print(f" {title}")
    print("=" * 60)

def test_health():
    print_separator("C2. Testing Health Endpoint (/health)")
    with httpx.Client(base_url=BASE_URL, timeout=10) as client:
        resp = client.get("/health")
        print(f"Status Code: {resp.status_code}")
        data = resp.json()
        print(f"Response: {json.dumps(data, indent=2)}")
        assert resp.status_code == 200, f"Expected 200, got {resp.status_code}"
        assert data["status"] == "ok"
        assert data["model"] == "intfloat/multilingual-e5-small"
        assert data["dimensions"] == 384
        assert data["max_seq_length"] == 512
        print(">>> SUCCESS: /health endpoint passed!")
        return data

def test_batch_embeddings():
    print_separator("C3. Testing Batch Embedding Request (/v1/embeddings)")
    payload = {
        "input_type": "passage",
        "texts": [
            "Spring Boot provides dependency injection.",
            "PostgreSQL stores relational data."
        ]
    }
    with httpx.Client(base_url=BASE_URL, timeout=30) as client:
        resp = client.post("/v1/embeddings", json=payload)
        print(f"Status Code: {resp.status_code}")
        data = resp.json()
        print(f"Model: {data.get('model')}")
        print(f"Dimensions: {data.get('dimensions')}")
        print(f"Total Vectors Returned: {len(data.get('data', []))}")
        print(f"Vector[0] dimension count: {len(data['data'][0]['embedding'])}")
        print(f"Vector[0] token count: {data['data'][0]['token_count']}")
        print(f"Vector[1] dimension count: {len(data['data'][1]['embedding'])}")
        print(f"Vector[1] token count: {data['data'][1]['token_count']}")
        
        assert resp.status_code == 200
        assert data["model"] == "intfloat/multilingual-e5-small"
        assert data["dimensions"] == 384
        assert len(data["data"]) == 2
        assert len(data["data"][0]["embedding"]) == 384
        assert len(data["data"][1]["embedding"]) == 384
        print(">>> SUCCESS: Batch embedding request passed!")
        return data

def test_prefix_conventions():
    print_separator("C4. Testing E5 Prefix Conventions (query vs passage)")
    text = "Machine learning architectures."
    with httpx.Client(base_url=BASE_URL, timeout=30) as client:
        # passage prefix: "passage: Machine learning architectures."
        resp_passage = client.post("/v1/embeddings", json={"input_type": "passage", "texts": [text]})
        emb_passage = resp_passage.json()["data"][0]["embedding"]
        tokens_passage = resp_passage.json()["data"][0]["token_count"]

        # query prefix: "query: Machine learning architectures."
        resp_query = client.post("/v1/embeddings", json={"input_type": "query", "texts": [text]})
        emb_query = resp_query.json()["data"][0]["embedding"]
        tokens_query = resp_query.json()["data"][0]["token_count"]

        print(f"Tokens for 'passage: {text}': {tokens_passage}")
        print(f"Tokens for 'query: {text}': {tokens_query}")
        print(f"Embeddings identical? {emb_passage == emb_query}")
        
        # In E5 models, query and passage prefixes produce distinct directional representations
        assert emb_passage != emb_query, "Passage and query embeddings must differ due to distinct prefixes"
        print(">>> SUCCESS: Asymmetric prefixing verified!")

def test_negative_cases():
    print_separator("C4. Testing Negative Cases")
    results = {}

    with httpx.Client(base_url=BASE_URL, timeout=10) as client:
        # 1. Empty text list
        print("\n1. Testing empty text list []...")
        resp = client.post("/v1/embeddings", json={"input_type": "passage", "texts": []})
        print(f"   Status: {resp.status_code}, Body: {resp.text}")
        assert resp.status_code == 422, f"Expected 422, got {resp.status_code}"
        results["Empty text list"] = {"status": resp.status_code, "passed": True}

        # 2. Empty string in text list
        print("\n2. Testing empty string in text list ['']...")
        resp = client.post("/v1/embeddings", json={"input_type": "passage", "texts": [""]})
        print(f"   Status: {resp.status_code}, Body: {resp.text}")
        assert resp.status_code == 422, f"Expected 422, got {resp.status_code}"
        results["Empty string in list"] = {"status": resp.status_code, "passed": True}

        # 3. Whitespace-only string in text list
        print("\n3. Testing whitespace-only text ['   ']...")
        resp = client.post("/v1/embeddings", json={"input_type": "passage", "texts": ["   "]})
        print(f"   Status: {resp.status_code}, Body: {resp.text}")
        assert resp.status_code == 422, f"Expected 422, got {resp.status_code}"
        results["Whitespace-only text"] = {"status": resp.status_code, "passed": True}

        # 4. More than 64 inputs (65 inputs)
        print("\n4. Testing more than 64 inputs (65 items)...")
        texts_65 = [f"Item {i}" for i in range(65)]
        resp = client.post("/v1/embeddings", json={"input_type": "passage", "texts": texts_65})
        print(f"   Status: {resp.status_code}, Body: {resp.text}")
        assert resp.status_code == 422, f"Expected 422, got {resp.status_code}"
        results["Exceeds 64 inputs"] = {"status": resp.status_code, "passed": True}

        # 5. Invalid input_type
        print("\n5. Testing invalid input_type ('document', 'invalid')...")
        resp = client.post("/v1/embeddings", json={"input_type": "invalid_type", "texts": ["Valid text"]})
        print(f"   Status: {resp.status_code}, Body: {resp.text}")
        assert resp.status_code == 422, f"Expected 422, got {resp.status_code}"
        results["Invalid input_type"] = {"status": resp.status_code, "passed": True}

        # 6. Service unavailable test (connecting to closed port 8002)
        print("\n6. Testing service unavailable on inactive port http://127.0.0.1:8002...")
        try:
            with httpx.Client(base_url="http://127.0.0.1:8002", timeout=2) as unavail_client:
                unavail_client.get("/health")
                assert False, "Expected connection error on port 8002"
        except (httpx.ConnectError, httpx.ConnectTimeout, httpx.NetworkError, httpx.TransportError) as e:
            print(f"   Properly caught connection exception: {type(e).__name__}")
            results["Service unavailable"] = {"status": f"Caught {type(e).__name__}", "passed": True}

    print("\n>>> ALL NEGATIVE TESTS PASSED!")
    return results

if __name__ == "__main__":
    test_health()
    test_batch_embeddings()
    test_prefix_conventions()
    test_negative_cases()
    print("\n" + "=" * 60)
    print(" ALL TESTS IN GROUP C COMPLETED SUCCESSFULLY!")
    print("=" * 60)
