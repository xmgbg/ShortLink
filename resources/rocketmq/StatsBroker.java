import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;

/**
 * 使用 RocketMQ 二进制发行包的 lib 目录。默认只读，输出 Broker 消费积压和保留的死信条数。
 * java -cp "ROCKETMQ_HOME/lib/*" StatsBroker.java 127.0.0.1:9876
 * 修复故障后，可在命令末尾追加 replay 和一条死信的物理消息 ID（offsetMsgId）。
 * 自定义环境通过 -Dstats.group、-Dstats.topic、-Dstats.tag 指定与应用相同的值。
 */
public class StatsBroker {
    public static void main(String[] args) throws Exception {
        if (args.length != 1 && !(args.length == 3 && "replay".equals(args[1]))) {
            throw new IllegalArgumentException("StatsBroker.java <nameServer> [replay <offsetMsgId>]");
        }
        String group = System.getProperty("stats.group", "short-link-stats-consumer-group");
        String topic = System.getProperty("stats.topic", "short-link-stats-topic");
        String dlq = "%DLQ%" + group;
        DefaultMQAdminExt admin = new DefaultMQAdminExt();
        admin.setNamesrvAddr(args[0]);
        admin.start();
        try {
            if (args.length == 3) {
                MessageExt dead = admin.viewMessage(args[2]);
                if (!dlq.equals(dead.getTopic()) || dead.getKeys() == null || dead.getKeys().isBlank()) {
                    throw new IllegalArgumentException("请选择当前统计消费组中带业务键的死信");
                }
                replay(args[0], topic, dead);
                return;
            }
            long lag = admin.examineConsumeStats(group, topic).computeTotalDiff();
            long retained = 0;
            if (admin.fetchAllTopicList().getTopicList().contains(dlq)) {
                retained = admin.examineTopicStats(dlq).getOffsetTable().values().stream()
                        .mapToLong(offset -> offset.getMaxOffset() - offset.getMinOffset()).sum();
            }
            System.out.println("short_link_stats_consumer_lag " + lag);
            System.out.println("short_link_stats_dlq_retained " + retained);
        } finally {
            admin.shutdown();
        }
    }

    private static void replay(String nameServer, String topic, MessageExt dead) throws Exception {
        DefaultMQProducer producer = new DefaultMQProducer("short-link-stats-replay");
        producer.setNamesrvAddr(nameServer);
        producer.start();
        try {
            String tag = System.getProperty("stats.tag", "stats");
            SendResult result = producer.send(new Message(topic, tag, dead.getKeys(), dead.getBody()));
            if (result.getSendStatus() != SendStatus.SEND_OK) {
                throw new IllegalStateException("重放未确认 " + result.getSendStatus());
            }
            System.out.println("已重新投递 eventKey=" + dead.getKeys());
        } finally {
            producer.shutdown();
        }
    }
}
