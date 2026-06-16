var script = document.createElement('script');
script.setAttribute('type', 'text/javascript');
script.setAttribute('src', '/js/qrcode.min.js');
document.body.appendChild(script);
$(function() {

    var str = '<div id="qrcode" style="background: rgba(0, 0, 0, 0.5);position: fixed;width: 100%;height: 100%;top: 0;left: 0;display:none;">' + '<div id="wechat-qrcode" style="background: #fff;width: 180px;height: 180px;position: absolute;top: 50%;left: 50%;transform: translate(-50%, -60%);padding: 10px;">' + '</div>' + '<div style="position: absolute;width: 300px;top: 65%;left: 50%;transform: translate(-50%, -50%);">' + '<p style="text-align: center; color: #fff; font-size: 16px;">微信里点“发现”，扫一下<br>二维码便可将网页分享至朋友圈或好友</p>' + '</div>' + '</div>';
    var shareUrl = window.location.href;
    var node = document.querySelector("body");
    node.insertAdjacentHTML('beforeEnd', str);
    var qrs = document.getElementById('qrcode');
    qrs.addEventListener('click',
    function() {
        qrs.style.display = "none"
    })
    // 分享到qq，新浪微博，qq空间，微信
    function shareTo(stype, title, url) {
        let shareTitle = title //标题
        let imgUrl = url //图片
        //qq空间接口的传参
        if (stype == 'qzone') {
            window.open('https://sns.qzone.qq.com/cgi-bin/qzshare/cgi_qzshare_onekey?url=' + document.location.href + '?sharesource=qzone&title=' + shareTitle + '&pics=' + imgUrl + '&summary=' + document.querySelector('meta[name="description"]').getAttribute('content'));
        }
        //新浪微博接口的传参
        if (stype == 'sina') {
            window.open('http://service.weibo.com/share/share.php?url=' + document.location.href + '?sharesource=weibo&title=' + shareTitle + '&pic=' + imgUrl + '&appkey=70876773');
        }
        //qq好友接口的传参
        if (stype == 'qq') {
            window.open('http://connect.qq.com/widget/shareqq/index.html?url=' + document.location.href + '?sharesource=qzone&title=' + shareTitle + '&pics=' + imgUrl + '&summary=' + document.querySelector('meta[name="description"]').getAttribute('content') + '&desc=' + shareTitle);
        }
        //生成二维码给微信扫描分享，php生成，也可以用jquery.qrcode.js插件实现二维码生成
    }
    // 分享到qq
    $(".shareTo_qq").click(function() {
        shareTo("qq", "同济医院新闻公告", "http://dev.pannacloud.com/new-tjh/images/news/news_detail_img.png")
    })
    // 分享到新浪微博
    $(".shareTo_sina").click(function() {
        shareTo("sina", "同济医院新闻公告", "http://dev.pannacloud.com/new-tjh/images/news/news_detail_img.png")
    })
    // 分享到qq空间
    $(".shareTo_qzone").click(function() {
        shareTo("qzone", "同济医院新闻公告", "http://dev.pannacloud.com/new-tjh/images/news/news_detail_img.png")
    })
    // 分享到wechat
    window.onload = function() {
        var qrcode = new QRCode(document.getElementById("wechat-qrcode"), {
            width: 160,
            height: 160,
        });
        qrcode.makeCode(shareUrl);
        setTimeout(function(){
            $('#wechat-qrcode').children('canvas').attr('id','hbcanvas')
            var cvs2 = document.getElementById("hbcanvas");
            var ctx2 = cvs.getContext('2d');
          function setimg(){  
            if($('.codeimg').attr('src')==''){
              var src2 = cvs2.toDataURL("image/png");
              setTimeout(function(){
                $('.codeimg').attr('src',src2);  
                if($('.codeimg').attr('src')==''){
                  setTimeout(function(){
                    setimg()
                      },500)    
                      }   
                      },200)
                      }
                      }
                      setimg()
            
        },100)
    }

    $(".shareTo_wechat").click(function() {
        if ($("#wechat-qrcode img").length == 0) {
            var qrcode = new QRCode(document.getElementById("wechat-qrcode"), {
                width: 160,
                height: 160,
            });
            qrcode.makeCode(shareUrl);
        }
        $('#qrcode').show();
    })

    // 根据a的href的后缀名显示对应图标    
    for (let i = 0; i < $(".news_detail_files li").length; i++) {
        var href = $(".news_detail_files li").eq(i).children("a").attr("href") 
        var index = href.lastIndexOf(".");
        var format = href.substr(index + 1)

        console.log(format) 
        if (format == "xls" || format == "xlsx") {
            $(".news_detail_files li").eq(i).children("a").prepend('<i class="new_iconfont news_file_xls icon-excel"></i>')
            // $(".news_detail_files li").eq(i).children().children("i").removeClass("news_file_xls icon-excel news_file_pdf icon-pdf news_file_doc icon-word").addClass("news_file_xls icon-excel")
        } else if (format == "pdf") {
            $(".news_detail_files li").eq(i).children("a").prepend('<i class="new_iconfont news_file_pdf icon-pdf"></i>')
            // $(".news_detail_files li").eq(i).children().children("i").removeClass("news_file_xls icon-excel news_file_pdf icon-pdf news_file_doc icon-word").addClass("news_file_pdf icon-pdf")
        } else if (format == "doc" || format == "docx") {
            $(".news_detail_files li").eq(i).children("a").prepend('<i class="new_iconfont news_file_doc icon-word"></i>')
            // $(".news_detail_files li").eq(i).children().children("i").removeClass("news_file_xls icon-excel news_file_pdf icon-pdf news_file_doc icon-word").addClass("news_file_doc icon-word")
        }
    }

})
