"""Backend mẫu: nhận câu hỏi từ app, xác định môn, giải, tự kiểm tra, chỉ trả đáp án cuối.
Chạy:  pip install flask anthropic
       ANTHROPIC_API_KEY=... APP_TOKEN=bimat flask --app server run --port 8000
Triển khai sau HTTPS (app chặn HTTP thường)."""
import json, os, re
from collections import Counter
from concurrent.futures import ThreadPoolExecutor

import anthropic
from flask import Flask, jsonify, request

app = Flask(__name__)
client = anthropic.Anthropic()
MODEL = os.environ.get("MODEL", "claude-sonnet-5-5")
TOKEN = os.environ.get("APP_TOKEN", "")

SYSTEM = """Bạn nhận danh sách câu hỏi (OCR từ màn hình, có thể sai chính tả hoặc lẫn ký tự).
Với mỗi câu: xác định môn học và dạng câu hỏi, giải, rồi tự kiểm tra lại kết quả.
Viết quá trình làm trong <work>...</work>. Sau đó xuất đúng một khối:
<json>{"answers":[{"number":1,"answer":"A"}]}</json>
Trắc nghiệm: answer là một chữ cái (nhiều chữ cách nhau dấu phẩy nếu đề yêu cầu chọn nhiều).
Câu khác: đáp án ngắn nhất có thể. Nếu OCR quá lỗi để xác định: "?"."""


def ask(qs, extra=""):
    msg = client.messages.create(
        model=MODEL, max_tokens=4000, system=SYSTEM + extra,
        messages=[{"role": "user", "content": json.dumps(qs, ensure_ascii=False)}],
    )
    text = "".join(b.text for b in msg.content if b.type == "text")
    m = re.search(r"<json>(.*?)</json>", text, re.S)
    return {a["number"]: str(a["answer"]).strip() for a in json.loads(m.group(1))["answers"]}


@app.post("/solve")
def solve():
    if TOKEN and request.headers.get("Authorization") != f"Bearer {TOKEN}":
        return "", 401
    qs = request.get_json()["questions"][:20]

    with ThreadPoolExecutor(2) as ex:                      # giải 2 lần độc lập
        r1, r2 = ex.map(lambda _: ask(qs), range(2))

    final = {q["number"]: r1[q["number"]] for q in qs
             if q["number"] in r1 and r1.get(q["number"]) == r2.get(q["number"])}
    diff = [q for q in qs if q["number"] not in final]     # lệch nhau -> lần 3 làm trọng tài
    if diff:
        r3 = ask(diff, "\nĐây là lần kiểm tra thứ ba: giải thật cẩn thận từng bước.")
        for q in diff:
            n = q["number"]
            votes = Counter(v for v in (r3.get(n), r1.get(n), r2.get(n)) if v)
            final[n] = votes.most_common(1)[0][0] if votes else "?"

    return jsonify(answers=[{"number": n, "answer": a} for n, a in final.items()])
