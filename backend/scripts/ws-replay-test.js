const BASE = "https://krikbuzz-backend-tygn.onrender.com";
const WS_URL = "wss://krikbuzz-backend-tygn.onrender.com/ws";

async function main() {
    const response = await fetch(`${BASE}/api/matches/demo/balls?since=0`);

    if (!response.ok) {
        throw new Error(`Balls API failed: HTTP ${response.status}`);
    }

    const data = await response.json();
    const balls = data.balls || [];

    if (balls.length < 4) {
        throw new Error("Not enough stored balls to test replay.");
    }

    const latestSeq = Math.max(...balls.map(ball => ball.seq));
    const since = latestSeq - 4;

    console.log("Latest stored sequence:", latestSeq);
    console.log("Connecting from sequence:", since);

    const ws = new WebSocket(
        `${WS_URL}?matchId=demo&since=${since}`
    );

    const received = [];
    let replayCount = 0;
    let liveCount = 0;
    let replayComplete = false;

    const timeout = setTimeout(() => {
        console.log("Timed out waiting for live deliveries.");
        ws.close();
    }, 25000);

    ws.onopen = () => console.log("WebSocket CONNECTED");

    ws.onmessage = event => {
        const message = JSON.parse(event.data);

        if (message.type !== "ball") {
            console.log("Other event:", message.type);
            return;
        }

        received.push(message.seq);

        if (!replayComplete) {
            replayCount++;
            console.log("REPLAY | seq:", message.seq);
        } else {
            liveCount++;
            console.log("LIVE   | seq:", message.seq);
        }

        if (!replayComplete && replayCount === 4) {
            replayComplete = true;
            console.log("Replay phase complete.");
        }

        if (liveCount >= 2) {
            clearTimeout(timeout);

            const ordered = received.every(
                (seq, index) => index === 0 || seq > received[index - 1]
            );

            console.log("\n========== RESULTS ==========");
            console.log("Replay deliveries:", replayCount);
            console.log("Live deliveries:", liveCount);
            console.log("Sequences:", received.join(", "));
            console.log("Strictly increasing:", ordered);
            console.log(
                "RESULT:",
                replayCount === 4 && liveCount >= 2 && ordered
                    ? "PASS"
                    : "FAIL"
            );

            ws.close();
        }
    };

    ws.onerror = () => {
        clearTimeout(timeout);
        console.error("WebSocket ERROR");
    };

    ws.onclose = () => {
        clearTimeout(timeout);
        console.log("WebSocket DISCONNECTED");
    };
}

main().catch(error => {
    console.error(error);
    process.exitCode = 1;
});
