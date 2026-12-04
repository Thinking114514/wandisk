// 腕盘登录凭证捕获扩展
// 网页 JS（document.cookie）读不到 HttpOnly 的 BDUSS，
// 但 WebExtension 的 browser.cookies API 可以。这里轮询 + 事件双保险，
// 一旦捕获到 BDUSS 就通过 browser.runtime.sendMessage 回传给宿主 App。

"use strict";

let reported = false;

function report() {
  if (reported) return;
  try {
    browser.cookies.getAll({ domain: "baidu.com" }).then(function (cs) {
      if (reported) return;
      var bduss = null, stoken = null;
      for (var i = 0; i < cs.length; i++) {
        var c = cs[i];
        if (c.name === "BDUSS") bduss = c.value;
        else if (c.name === "STOKEN") stoken = c.value;
      }
      if (bduss) {
        reported = true;
        browser.runtime.sendMessage({
          type: "cookies",
          bduss: bduss,
          stoken: stoken || null,
        }).catch(function (e) {
          console.error("sendMessage failed: " + e);
          reported = false;
        });
      }
    }).catch(function (e) {
      console.error("cookies.getAll failed: " + e);
    });
  } catch (e) {
    console.error("report error: " + e);
  }
}

if (browser.cookies.onChanged) {
  browser.cookies.onChanged.addListener(function (info) {
    if (info && info.cookie && info.cookie.name === "BDUSS") {
      // 稍等 STOKEN 也落盘后再一并上报
      setTimeout(report, 1500);
    }
  });
}

// 兜底轮询：登录成功但事件漏发时也能捕获
setInterval(report, 4000);
report();
