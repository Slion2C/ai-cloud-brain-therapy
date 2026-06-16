(function () {
  if (location.protocol !== 'file:') return;
  if (!window.attachEvent) window.attachEvent = function () {};
  if (!window.detachEvent) window.detachEvent = function () {};
  var OriginalXHR = window.XMLHttpRequest;
  if (OriginalXHR) {
    window.XMLHttpRequest = function () {
      var xhr = new OriginalXHR();
      var open = xhr.open;
      xhr.open = function (method, url) {
        if (typeof url === 'string' && url.indexOf('/api/sys/stl/actions/dynamic') !== -1) {
          arguments[1] = 'data:application/json,{"offline":true}';
        }
        return open.apply(xhr, arguments);
      };
      return xhr;
    };
  }
  if (window.fetch) {
    var originalFetch = window.fetch.bind(window);
    window.fetch = function (url, options) {
      if (typeof url === 'string' && url.indexOf('/api/sys/stl/actions/dynamic') !== -1) {
        return Promise.resolve(new Response('{"offline":true}', { status: 200, headers: { 'Content-Type': 'application/json' } }));
      }
      return originalFetch(url, options);
    };
  }
})();
