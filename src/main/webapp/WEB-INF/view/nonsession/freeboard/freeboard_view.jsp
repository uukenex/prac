<%
    response.setHeader("Cache-Control", "no-cache");
    response.setHeader("Cache-Control", "no-store");
    response.setDateHeader("Expires", 0);
    response.setHeader("Pragma", "no-cache");
%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
	pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core"%>
<%@ taglib prefix="sform" uri="http://www.springframework.org/tags/form"%>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt"%>
<!DOCTYPE html>
<html lang="ko">
<head>

<meta http-equiv="Content-Type" content="text/html; charset=UTF-8">

	<meta name="viewport" content="width=device-width, initial-scale=1" />
	<meta name="description" content="SlidesJS is a simple slideshow plugin for jQuery. Packed with a useful set of features to help novice and advanced developers alike create elegant and user-friendly slideshows.">
 	<meta name="author" content="Nathan Searles">
  		
		<!--[if lte IE 8]><script src="assets/js/ie/html5shiv.js"></script><![endif]-->
		<link rel="stylesheet" href="<%=request.getContextPath() %>/assets/css/main.css?v=<%=System.currentTimeMillis() %>" />
		<link rel="stylesheet" href="<%=request.getContextPath() %>/assets/css/fancy.css" />
		<!--[if lte IE 8]><link rel="stylesheet" href="assets/css/ie8.css" /><![endif]-->
		
		<link rel="stylesheet" href="<%=request.getContextPath()%>/assets/css/font-awesome.min.css">

<title><c:out value="${comment.commentName}"/> ::: TH-HOME</title>

</head>
<body>

	<!-- Drop Menu Header -->
	<jsp:include page="../layout/dropMenu_header.jsp" /> 
	<!-- Menu Bar Header -->
	<jsp:include page="../layout/menubar_header.jsp" />
	
	<!-- jqeury 이후 호출 -->
	<script src="<%=request.getContextPath()%>/game_set/js/comutil.js?v=<%=System.currentTimeMillis()%>"></script>
	
	<div id="page-wrapper" class="boardPage-Wrapper">
		<div id="main">
			<div class="container">
				<div class="row main-row">
				
					<!-- Board Left Menu -->
						<jsp:include page="../layout/board_left_menu.jsp" />
						
					<!-- Board body part -->
						<div class="8u 12u(mobile) important(mobile)">
							<section class="middle-content" >
								<form>
									<div>
										<section>
											<input type="button" value="목록" id="listview" class="boardButtonStyle2">
											<%-- [2026-12-24] 로그인하면 완료 처리 / 완료 취소(목록 제목 앞에 초록 체크) --%>
											<c:if test="${Users != null}">
											<input type="button" id="doneToggle" value="${comment.doneYn == 'Y' ? '↩️ 완료 취소' : '✅ 완료 처리'}" style="${comment.doneYn == 'Y' ? '' : 'background:#1f9d4c;color:#fff'}">
											</c:if>
											<c:if test="${comment.userId==Users.userId }">
											<input type="submit" value="수정하기" formaction="/session/freeUpdate" formmethod="post">
											</c:if>
											<c:if test="${comment.shareYn == '1' and (Users.userId == 'SUHWANYUN' or Users.userId == 'THJEON') }">
											<input type="submit" value="수정하기Master" formaction="/session/freeUpdate" formmethod="post">
											</c:if>
											<%-- [2026-09-16 신설] thjeon 전용: 이 글을 비밀게시판으로 이동(같은 COMMENT_NO를
												 그대로 쓰므로 댓글도 함께 옮겨진다). --%>
											<c:if test="${'THJEON'==Users.userId }">
											<input type="submit" value="🔒 비밀게시판으로 이동" formaction="/session/moveFreeToSecret" formmethod="post"
												onclick="return confirm('이 글을 비밀게시판으로 이동할까요? (자유게시판에서는 사라집니다)');">
											</c:if>
										</section>
										<hr id="boardTitleHrStyle1">
										<h3 id="boardTitleSytle1"><c:if test="${comment.doneYn == 'Y'}"><span style="color:#1f9d4c;font-weight:bold" title="완료">✅ 완료</span> </c:if><c:out value="${comment.commentName}"/></h3>
										<input type="hidden" name="commentNo" value="${comment.commentNo }" />
										<hr id="boardTitleHrStyle1">
										<table style="border:2px solid #1DDB16">
											<colgroup>
												<col width="15%" />
												<col width="17%" />
												<col width="15%" />
												<col width="*%" />
											</colgroup>
											<tr>
												<td>작성자</td>
												<input type="hidden" name="userId" value="${comment.userId }" />
												<td class="boardTitleSort boardFontBold"><c:out value="${comment.userNick}"/></td>
												<td>작성일</td>
												<td class="boardTitleSort boardFontBold2">
													<fmt:formatDate value="${comment.commentDate}"
																			pattern="yyyy-MM-dd HH:mm:ss" var="fmtDate" /> ${fmtDate}
												</td>
											</tr>
												<tr style="border:1px solid #1DDB16;" >
													<!-- [2026-09-12] 비밀글인데 비로그인 상태면 controller(FreeController.noticeView)가
														 secretLocked=true + commentContent="" 로 넘겨준다. 원문 대신 잠금 안내만 표시. -->
													<c:choose>
														<c:when test="${secretLocked}">
															<td colspan="4" class="boardTitleSort" style="padding-bottom: 50px; height: 150px;">🔒 비밀글입니다. 로그인 후 확인할 수 있습니다.</td>
														</c:when>
														<c:otherwise>
															<td colspan="4" class="boardTitleSort" style="padding-bottom: 50px; height: 150px;">${comment.commentContent}</td>
														</c:otherwise>
													</c:choose>
												</tr>
											<tr>
												<td colspan="4">
													<ul class="boardButtonList">
														<li>
																												<c:choose>
													 		<c:when test="${comment.userId==Users.userId }">
													 		<!-- <input type="submit" value="수정" formaction="/session/freeUpdate" formmethod="post" class="boardButtonStyle1"> -->
																<!-- <input type="submit" value="삭제" formaction="/freeDelete" formmethod="post" class="boardButtonStyle1"> -->
																
															</c:when>
																<c:when test="${'THJEON'==Users.userId }">
																<!-- <input type="submit" value="수정" formaction="/session/freeUpdate" formmethod="post" class="boardButtonStyle1"> -->
																<!-- <input type="submit" value="삭제" formaction="/freeDelete" formmethod="post" class="boardButtonStyle1"> -->
																
															</c:when>
															</c:choose>
													 <%-- 		<c:if test="${comment.userId==Users.userId }">
																<input type="submit" value="삭제" formaction="/freeDelete"
																			formmethod="post" class="boardButtonStyle1">
															</c:if>
															<c:if test="${'THJEON'==Users.userId }">
																<input type="submit" value="삭제" formaction="/freeDelete"
																			formmethod="post" class="boardButtonStyle1">
															</c:if>
													 	</li>
													 	<li>
													 		<c:if test="${comment.userId==Users.userId }">
																<input type="submit" value="수정" formaction="/session/freeUpdate"
																			formmethod="post" class="boardButtonStyle1">
															</c:if>
															<c:if test="${'THJEON'==Users.userId }">
																<input type="submit" value="수정" formaction="/session/freeUpdate"
																			formmethod="post" class="boardButtonStyle1">
															</c:if> --%>
													 	</li>
													 </ul>
												</td>
											</tr>
										</table>
									</div>
									
									<!-- [2026-09-12] 잠긴 비밀글이면 댓글 목록/작성란도 함께 숨긴다(원문이 이미 안 보이는데
										 댓글만 보이는 건 의미가 없음). -->
									<c:if test="${!secretLocked}">
									<hr id="boardTitleHrStyle2">
									<div>
										<table class="board_view" border="1">
												<colgroup>
													<col width="15%">
													<col width="17%">
													<col width="15%">
													<col width="*%">
												</colgroup>
												
												
												<c:forEach var="reply" items="${replys }">
												<tbody id="replyContentViewTableBody" style="border:2px solid #FFA2A2">
								            	<tr>
								            		<td>작성자</td>
								            		<td class=boardFontBold><c:out value="${reply.userNick}"/></td>
								            		<td>작성일</td>
								            		<td class="boardTitleSort">
								            			<fmt:formatDate value="${reply.replyDate }"
														pattern="yy-MM-dd HH:mm:ss" var="fmtDate" /> ${fmtDate}
													</td>
													<%--
													<td class="board_reply_button_view">
														<c:choose>
													 		<c:when test="${reply.userId==Users.userId }">
																														<input type="hidden" name="replyNo" value="${ reply.replyNo}">
																<!-- <input type="submit" value="삭제" formaction="/replyDelete" formmethod="post" class="boardButtonStyle1"> -->					
															</c:when>
																<c:when test="${'THJEON'==Users.userId }">
																														<input type="hidden" name="replyNo" value="${ reply.replyNo}">
																<!-- <input type="submit" value="삭제" formaction="/replyDelete" formmethod="post" class="boardButtonStyle1"> -->	
																
															</c:when>
															</c:choose>
													</td>
													 --%>
								            	</tr>
												<tr>
													<td colspan="4" class="boardTitleSort" style="border:1px solid #FFA2A2">
													<pre style="padding-bottom: 50px;"> <c:out value="${reply.replyContent}"/></pre> 
													</td>
												</tr>
										</c:forEach>
										</tbody>
									</table>
									<hr id="boardTitleHrStyle2">
									
									</div>
									
									<!-- 답변 작성하는 부분 -->
									<div id="boardReplyWritter">
										<table>
											<colgroup>
												<col width="10%" />
												<col width="*%" />
												<col width="10%" />
											</colgroup>
											<tr>
												<td><label for="replyContent"><i class="fa fa-key fa-2x"></i></label></td>
												<c:if test="${!empty Users.userId }">
												<td>
													<textarea cols="75" rows="2" id="replyContent" placeholder="댓글을 입력하세요."></textarea>
												</td>
												<td>
													<input type="button" value="등록" id="replyRegist" class="boardButtonStyle3">
												</td>
												</c:if>
												<c:if test="${empty Users.userId }">
												<td>
													<textarea cols="75" rows="2" id="replyContent" placeholder="로그인 해주세요" readonly="readonly"></textarea>
												</td>
				
												</c:if>
											</tr>
										</table>
									</div>
									</c:if>
								</form>
							</section>
						</div>
				</div>
			</div>
		</div>
	</div>


<script src="<%=request.getContextPath() %>/assets/js/jquery.min.js"></script>
	<script>
	
		$("#listview").on("click", function() {
			location.href = "free?page=1";
		});
		// [2026-12-24] 완료 처리 / 취소
		$("#doneToggle").on("click", function () {
			$.post("<%=request.getContextPath()%>/freeDone", { commentNo: "${comment.commentNo}", done: "${comment.doneYn}" == "Y" ? "N" : "Y" }, function (r) {
				if (r == "OK") location.reload();
				else if (r == "LOGIN") alert("로그인 후 완료 처리할 수 있어요.");
				else alert("완료 처리에 실패했어요. 다시 시도해 주세요.");
			});
		});
		
		<c:url value="/session/replyRegist" var="replyRegist" />
		
		$("#replyRegist").on("click",function(){
			$.ajax({
			type:"post",
			url:"${replyRegist}",
			data:{
				userId:"${Users.userId}",
				replyContent:$("#replyContent").val(),
				commentNo:"${comment.commentNo}"
			},
			success:function(res){
				alert("등록되었습니다.");
				location.reload();
				/*
				console.log(res);
				$("#replyContentViewTableBody").empty();
				console.log($("#replyContentViewTableBody")[0]);
				$("#replyContent").val("");
				alert("등록완료");
				$(res).each(function(idx,item){
					console.log(item);
				
					console.log(item.replyCommentNo);
					
					var replyId = item.userId;
					var date=new Date(item.replyDate);
					var year = date.getFullYear().toString();
					var month = (date.getMonth()+1).toString();
					var day = date.getDate().toString();
					var hour = date.getUTCHours();
					var minute= date.getMinutes();
					var second= date.getSeconds();
					if(day<10){
						day="0"+day;
					}
					year=year.substr(2,2);
					var newDate = year+"-"+month+"-"+day+" "+hour+":"+minute+":"+second;
					if(replyId=='${Users.userId }'){
						$("#replyContentViewTableBody")[0].innerHTML+=
							"<tr> <td class='boardFontBold'>" + item.userNick 
							+"</td> <td> <i class='fa fa-ellipsis-v'> </i> </td>"
							+"<td class='boardTitleSort'>"
							+newDate + "</td> <td>" 
							*/
							/* 
							알고보니없음...
							+"<input type='submit' value='수정' formaction='/session/replyUpdate'"
							+"formmethod='post' class='boardButtonStyle1'>" 
							+"</td> <td>" 
							*/
							/* +"<input type='hidden' name='replyNo' value='${ reply.replyNo}'>"
							+"<input type='submit' value='삭제' formaction='/replyDelete'"
							+"formmethod='post' class='boardButtonStyle1'>" */ 
					/*
							+"</td> </tr>" 
							+"<tr> <td colspan='4' class='boardTitleSort'>" 
							+"<pre>"+item.replyContent1 + "</pre>"+"</td> </tr>";
					}
					else{
						$("#replyContentViewTableBody")[0].innerHTML+=
							"<tr> <td class='boardFontBold'>" + item.userNick 
							+"</td> <td> <i class='fa fa-ellipsis-v'> </i> </td>"
							+"<td class='boardTitleSort'>"
							+newDate + "</td> <td>" 
							+"</td> </tr>" 
							+"<tr> <td colspan='4' class='boardTitleSort'>" 
							+"<pre>"+item.replyContent1 + "</pre>"+ "</td> </tr>";
					}
					
				});*/
			},
			error:function(request,status,error){
				alert(request.responseText);
			}
			});
		});
		
		
		
		
		$(document).on("ready", function() {
			resize_event();
		});
		
		var img = document.getElementsByTagName('img'); 
		for (var x = 0; x < img.length; x++) {
			img.item(x).onclick=function() {
				var img = new Image;
				img.src = this.src;
				var w = window.open("",'_blank','width=880,height=510');
				w.document.write(img.outerHTML);
			}; 
		}
	</script>
	
	<script>
		//var beforeBoard, nowBoard;
		//beforeBoard = document.getElementById("current");
		//beforeBoard.id = beforeBoard.id.replace("");
		//$(".freeBoard").attr('id', 'current');
	</script>
	
	
</body>
</html>