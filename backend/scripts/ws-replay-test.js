async function main() {
    const response = await fetch("http://localhost:8080/api/matches/demo/balls?since=0");
    const data = await response.json();

    const balls = data.balls || [];
    const latestSeq = balls.length ? balls[balls.length - 1].seq : 0;
    const since = Math.max(0, latestSeq - 3);

    console.log("Latest stored sequence:", latestSeq);
    console.log("Connecting from sequence:", since);

    const ws = new WebSocket(
        `ws://localhost:8080/ws?matchId=demo&since=${since}`
    );

    let received = 0;

    ws.onopen = () => console.log("WebSocket CONNECTED");

    ws.onmessage = (event) => {
        const ball = JSON.parse(event.data);
        received++;

        console.log(
            received <= 4 ? "REPLAY" : "LIVE",
            "| seq:", ball.seq,
            "| runs:", ball.totalRuns,
            "| wicket:", ball.isWicket
        );

        if (received >= 6) {
            ws.close();
            console.log("TEST COMPLETE");
        }
    };

    ws.onerror = () => console.log("WebSocket ERROR");
    ws.onclose = () => console.log("WebSocket DISCONNECTED");
}

main().catch(console.error);main().catch(console.error);
