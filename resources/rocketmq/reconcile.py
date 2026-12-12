"""核对同一双写窗口的应用日志、Redis Stream 和访问明细，仅读取导出的文件。

1. 临时开启 com.nageoffer.shortlink.project.mq.StatsMetrics 的 DEBUG 日志。
2. 记录窗口起止 Stream ID。等待发送回调、重试和消费积压结束，导出该窗口：
   redis-cli --raw XRANGE short-link:stats-stream START_ID END_ID > stream.txt
   mysql -N -e "SELECT event_key FROM t_link_access_logs WHERE id > START AND id <= END AND event_key IS NOT NULL" > db.txt
3. python reconcile.py app.log stream.txt db.txt
窗口须覆盖同一批访问，跨进程时合并各实例日志。原始 Stream 含访客信息，仅在本地核对。
"""
import argparse
import json
import re
from collections import Counter
from pathlib import Path


def stream_keys(lines):
    for line in lines:
        if line.strip() == "statsRecord":
            event = json.loads(next(lines))
            yield event["keys"]


def reconcile(log, stream, database):
    generated = Counter()
    rocket = Counter()
    failures = Counter()
    for line in log:
        match = re.search(r"stats-event (\S+) (\S+)", line)
        if not match:
            continue
        stage, key = match.groups()
        if stage == "generated":
            generated[key] += 1
        elif stage == "rocketmq-success":
            rocket[key] += 1
        elif stage.endswith("-failure"):
            failures[(stage, key)] += 1

    expected = Counter(generated.keys())
    print(f"生成 {generated.total()}，唯一事件 {len(expected)}，发送异常 {failures.total()}")
    ok = bool(expected) and not failures
    sources = {
        "生成记录": generated,
        "RocketMQ 发送确认": rocket,
        "Redis Stream": Counter(stream_keys(iter(stream))),
        "访问明细": Counter(line.strip() for line in database if line.strip()),
    }
    for name, actual in sources.items():
        missing = expected.keys() - actual.keys()
        extra = actual.keys() - expected.keys()
        repeated = actual - Counter(actual.keys())
        print(f"{name} {actual.total()}，缺失 {len(missing)}，多出 {len(extra)}，重复 {repeated.total()}")
        for label, keys in (("缺失", missing), ("多出", extra), ("重复", repeated)):
            for key in sorted(keys):
                print(name, label, key, actual[key])
        ok = ok and actual == expected
    return ok


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("log", "stream", "database"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    with (args.log.open(encoding="utf-8-sig") as log,
          args.stream.open(encoding="utf-8-sig") as stream,
          args.database.open(encoding="utf-8-sig") as database):
        raise SystemExit(0 if reconcile(log, stream, database) else 1)
