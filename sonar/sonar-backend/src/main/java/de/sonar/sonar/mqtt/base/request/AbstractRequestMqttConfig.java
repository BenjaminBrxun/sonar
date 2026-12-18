package de.sonar.sonar.mqtt.base.request;

import de.sonar.sonar.mqtt.base.JsonPahoMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.dsl.IntegrationFlow;
import org.springframework.integration.mqtt.core.MqttPahoClientFactory;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;

/**
 * Abstract configuration class for MQTT request handling.
 */
public abstract class AbstractRequestMqttConfig {

    @Value("${spring.application.name}")
    private String applicationName;

    @Value("${mqtt.auto-startup:true}")
    private boolean autoStartup;

    protected abstract String getTopic();

    // 1. Outbound: Request

    public MessageChannel mqttRequestOutboundChannel() {
        return new DirectChannel();
    }

    public IntegrationFlow mqttRequestOutboundFlow(MessageHandler mqttRequestOutbound) {
        return IntegrationFlow.from(mqttRequestOutboundChannel())
                .handle(mqttRequestOutbound)
                .get();
    }

    public MessageHandler mqttRequestOutbound(
            MqttPahoClientFactory factory,
            JsonPahoMessageConverter converter
    ) {
        MqttPahoMessageHandler handler = new MqttPahoMessageHandler(applicationName + "_requestPublisherClient_" + getTopic(), factory);
        handler.setAsync(true);
        handler.setDefaultTopic("request/topic/" + getTopic());
        handler.setConverter(converter);
        return handler;
    }

    // 4. Inbound: Response

    public MessageChannel mqttReplyInboundChannel() {
        return new DirectChannel();
    }

    public IntegrationFlow mqttReplyInboundFlow(MqttPahoMessageDrivenChannelAdapter mqttReplyInbound) {
        return IntegrationFlow.from(mqttReplyInbound)
                .channel(mqttReplyInboundChannel())
                .get();
    }

    public MqttPahoMessageDrivenChannelAdapter mqttReplyInbound(
            MqttPahoClientFactory factory,
            JsonPahoMessageConverter converter) {
        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(
                        applicationName + "_responseReceiverClient_" + getTopic(), factory, "reply/topic/" + getTopic());
        adapter.setConverter(converter);
        adapter.setAutoStartup(autoStartup);
        return adapter;
    }
}