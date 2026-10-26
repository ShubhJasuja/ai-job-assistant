package com.jobassistant.service.assistance;

import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.util.Timeout;
import java.net.*;
import java.util.*;

/** Exact-origin contract, redirect denial and DNS validation in the connection resolver itself. */
public final class SafeEmployerHttp {
    public record Response(int status,String contentType,byte[] body){}
    private final URI origin;private final String prefix;private final boolean fixture;
    public SafeEmployerHttp(String origin,String prefix,boolean fixture){
        this.origin=URI.create(origin);this.prefix=prefix;this.fixture=fixture;
        if(this.origin.getHost()==null||this.origin.getUserInfo()!=null||this.origin.getQuery()!=null||this.origin.getFragment()!=null||!(this.origin.getPath().isEmpty()||this.origin.getPath().equals("/")))throw new IllegalArgumentException("Configure an exact employer origin");
        if(prefix==null||!prefix.startsWith("/")||!prefix.endsWith("/"))throw new IllegalArgumentException("Employer path prefix must start and end with /");
        validate(this.origin.resolve(prefix));
    }
    public URI validate(URI uri){
        if(uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null||!uri.getScheme().equals(origin.getScheme())||!uri.getHost().equalsIgnoreCase(origin.getHost())||port(uri)!=port(origin))throw new SecurityException("Destination is outside the authorized employer origin");
        String raw=uri.getRawPath().toLowerCase(Locale.ROOT);
        if(!uri.getPath().startsWith(prefix)||!uri.normalize().getPath().equals(uri.getPath())||raw.contains("%2e")||raw.contains("%2f")||raw.contains("%5c")||raw.contains("\\"))throw new SecurityException("Destination is outside the authorized form path");
        boolean localFixture=fixture&&uri.getScheme().equals("http")&&List.of("127.0.0.1","localhost","[::1]","::1").contains(uri.getHost());
        if(!localFixture&&(!uri.getScheme().equals("https")||port(uri)!=443||uri.getHost().contains(":")||uri.getHost().matches("[0-9.]+")))throw new SecurityException("Employer destinations require public HTTPS");
        return uri;
    }
    private static int port(URI u){return u.getPort()!=-1?u.getPort():"https".equals(u.getScheme())?443:80;}
    public static boolean publicAddress(InetAddress address){
        if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress())return false;
        byte[] a=address.getAddress();int x=a[0]&255,y=a[1]&255;
        if(a.length==4)return x!=0&&x!=127&&x<224&&!(x==100&&y>=64&&y<=127)&&!(x==192&&y==0)&&!(x==192&&y==168)&&!(x==198&&(y==18||y==19||y==51))&&!(x==203&&y==0)&&!(x==169&&y==254);
        return (x&0xe0)==0x20&&!(x==0x20&&y==0x02)&&!(x==0x20&&y==0x01&&((a[2]&255)==0x0d&&(a[3]&255)==0xb8||(a[2]==0&&a[3]==0)));
    }
    public Response execute(String method,URI uri,byte[] body,String contentType,Map<String,String> headers)throws Exception{
        validate(uri);if(!List.of("GET","POST").contains(method))throw new SecurityException("Unsupported employer request");
        if(body!=null&&body.length>12_000_000)throw new IllegalArgumentException("Application attachment exceeds request limit");
        var resolver=new SystemDefaultDnsResolver(){@Override public InetAddress[] resolve(String host)throws UnknownHostException{
            if(!host.equalsIgnoreCase(origin.getHost()))throw new UnknownHostException("Unapproved host");
            var addresses=super.resolve(host);for(var address:addresses)if(!publicAddress(address)&&!(fixture&&address.isLoopbackAddress()))throw new UnknownHostException("Private-network employer destination denied");return addresses;
        }};
        var manager=PoolingHttpClientConnectionManagerBuilder.create().setDnsResolver(resolver).build();
        try(var client=HttpClients.custom().setConnectionManager(manager).disableRedirectHandling().disableAutomaticRetries().disableCookieManagement()
            .setDefaultRequestConfig(RequestConfig.custom().setConnectionRequestTimeout(Timeout.ofSeconds(5)).setConnectTimeout(Timeout.ofSeconds(5)).setResponseTimeout(Timeout.ofSeconds(20)).build()).build()){
            var request=new HttpUriRequestBase(method,uri);headers.forEach(request::setHeader);
            if(body!=null)request.setEntity(new ByteArrayEntity(body,ContentType.parse(contentType)));
            return client.execute(request,response->{
                if(response.getCode()>=300&&response.getCode()<400)throw new java.io.IOException("Employer redirects are not authorized");
                var entity=response.getEntity();byte[] bytes=entity==null?new byte[0]:entity.getContent().readNBytes(2_000_001);
                if(bytes.length>2_000_000)throw new java.io.IOException("Employer response exceeds limit");
                return new Response(response.getCode(),entity==null?"text/plain":Objects.toString(entity.getContentType(),"text/plain"),bytes);
            });
        }
    }
}
