chrome.action.onClicked.addListener(async tab => {
  if (!tab.id) return;
  const existing=(await chrome.runtime.getContexts({})).find(context=>context.documentUrl?.startsWith(chrome.runtime.getURL('review.html'))&&context.windowId>=0);
  if(existing){await chrome.runtime.sendMessage({type:'TARGET',tabId:tab.id});await chrome.windows.update(existing.windowId,{focused:true});return;}
  await chrome.windows.create({url: chrome.runtime.getURL(`review.html#${tab.id}`), type: 'popup', width: 500, height: 800});
});
