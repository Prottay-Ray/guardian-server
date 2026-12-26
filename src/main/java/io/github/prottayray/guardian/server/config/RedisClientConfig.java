package io.github.prottayray.guardian.server.config;

import io.lettuce.core.resource.Delay;
import io.lettuce.core.resource.NettyCustomizer;
import io.lettuce.core.resource.Transports;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.resolver.dns.DnsAddressResolverGroup;
import io.netty.resolver.dns.DnsNameResolverBuilder;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.data.redis.autoconfigure.ClientResourcesBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Finds a Redis soon that comes back, also at another address, as after a failover or in a new container.
@Configuration(proxyBeanMethods = false)
public class RedisClientConfig {

    // The client would use an address for as long as the DNS server allows. For Docker, that is 10 minutes.
    private static final int ADDRESS_KEPT_SECONDS = 5;
    // The client would wait up to 30 seconds between two attempts to connect.
    private static final Duration LONGEST_PAUSE = Duration.ofSeconds(5);
    private static final int PAUSE_GROWTH = 2;
    /*
     * RedisOutageService asks every second. So a connection without any answer is dead, although nobody closed it, for
     * example because the computer of Redis has no power. The operating system would notice after about 15 minutes.
     */
    private static final int LONGEST_SILENCE_SECONDS = 10;

    @Bean
    ClientResourcesBuilderCustomizer quickReconnection() {
        return resources -> resources
                .addressResolverGroup(new DnsAddressResolverGroup(new DnsNameResolverBuilder()
                        .datagramChannelType(Transports.datagramChannelClass())
                        .socketChannelType(Transports.socketChannelClass().asSubclass(SocketChannel.class))
                        .ttl(0, ADDRESS_KEPT_SECONDS)))
                .reconnectDelay(Delay.exponential(Duration.ZERO, LONGEST_PAUSE, PAUSE_GROWTH, TimeUnit.MILLISECONDS))
                .nettyCustomizer(new SilenceLimit());
    }

    private static final class SilenceLimit implements NettyCustomizer {

        @Override
        public void afterChannelInitialized(Channel channel) {
            channel.pipeline().addFirst(new SilentConnectionHandler());
        }
    }

    private static final class SilentConnectionHandler extends ReadTimeoutHandler {

        SilentConnectionHandler() {
            super(LONGEST_SILENCE_SECONDS);
        }

        // Without an exception, for which the client would write a stack trace. RedisOutageService logs the outage.
        @Override
        protected void readTimedOut(ChannelHandlerContext context) {
            context.close();
        }
    }
}
