browser.runtime.sendNativeMessage("multishell", "settings").then(settings => {
  document.dispatchEvent(new CustomEvent("multishell-compat", {detail: settings}));
});
