
import json
import urllib.request
import urllib.parse
from concurrent.futures import ThreadPoolExecutor

BASE_URL = "http://localhost:8081"

def get_messages():
    with urllib.request.urlopen(f"{BASE_URL}/messages") as response:
        return json.loads(response.read().decode("utf-8"))

# Record the existing message count
before = get_messages()
initial_count = len(before)

def send_message(i):
    data = urllib.parse.urlencode({
        "username": f"LoadTest{i}",
        "content": f"Message {i}: é 你好 & = % \"special\""
    }).encode("utf-8")

    request = urllib.request.Request(
        f"{BASE_URL}/send",
        data=data,
        headers={"Content-Type": "application/x-www-form-urlencoded"},
        method="POST"
    )

    with urllib.request.urlopen(request) as response:
        return response.status

# Send 100 requests concurrently
with ThreadPoolExecutor(max_workers=100) as executor:
    statuses = list(executor.map(send_message, range(100)))

# Retrieve messages after the requests
after = get_messages()

ids = [message["id"] for message in after]

print("Successful POST requests:", statuses.count(200))
print("Failed POST requests:", len(statuses) - statuses.count(200))
print("Messages before:", initial_count)
print("Messages after:", len(after))
print("New messages:", len(after) - initial_count)
print("IDs unique:", len(ids) == len(set(ids)))
print("IDs increasing:", ids == sorted(ids))

assert statuses.count(200) == 100
assert len(after) - initial_count == 100
assert len(ids) == len(set(ids))
assert ids == sorted(ids)

print("\nALL TESTS PASSED!")
