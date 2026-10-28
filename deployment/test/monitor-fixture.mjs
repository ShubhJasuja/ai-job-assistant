import http from 'node:http';
let ready=true,accept=true;
const deliveries=[];
http.createServer(async(request,response)=>{
  const chunks=[];for await(const chunk of request)chunks.push(chunk);
  const body=Buffer.concat(chunks).toString();response.setHeader('Content-Type','application/json');
  if(request.url==='/ready'){response.statusCode=ready?200:503;response.end(JSON.stringify({status:ready?'UP':'DOWN'}));}
  else if(request.url==='/control'){const state=JSON.parse(body);ready=state.ready??ready;accept=state.accept??accept;response.end('{}');}
  else if(request.url==='/hook'){deliveries.push({id:request.headers['x-pathwise-event-id'],accepted:accept,payload:JSON.parse(body)});response.statusCode=accept?200:503;response.end('{}');}
  else if(request.url==='/deliveries')response.end(JSON.stringify(deliveries));
  else{response.statusCode=404;response.end('{}');}
}).listen(9080,'0.0.0.0');
