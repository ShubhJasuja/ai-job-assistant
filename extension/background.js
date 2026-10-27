chrome.action.onClicked.addListener(async tab => {
  if (!tab.id) return;
  await chrome.windows.create({url: chrome.runtime.getURL(`review.html#${tab.id}`), type: 'popup', width: 500, height: 800});
});
