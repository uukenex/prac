package my.prac.api.board.controller;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import my.prac.core.dto.CommentReply;
import my.prac.core.dto.Comments;
import my.prac.core.util.HtmlSanitizer;
import my.prac.core.dto.Users;
import my.prac.core.prjboard.service.CommentService;
import my.prac.core.prjuser.service.UserService;

/**
 * 자유게시판 ,댓글 ajax
 *
 */
@Controller
public class FreeController {
	static Logger log = LoggerFactory.getLogger(FreeController.class);

	@Resource(name = "core.prjuser.UserService")
	UserService userService;
	@Resource(name = "core.prjboard.CommentService")
	CommentService commentService;

	// 자유게시판 리스트 보기
	@RequestMapping(value = "/free", method = RequestMethod.GET)
	public String free(Model model, @RequestParam(required = false, defaultValue = "0") int page, HttpSession session) {
		List<Comments> comment = null;
		int freePageCount = 0;
		int totalPage = 0;

		if (page == 0) {
			page = 1;
		}
		try {
			comment = commentService.freeListByPage(page);
			freePageCount = commentService.freePageCount();
			totalPage = freePageCount / 10 + 1;
			if (freePageCount % 10 == 0) {
				totalPage -= 1;
			}
			if (freePageCount == 0) {
				totalPage = 0;
			}
		} catch (Exception e) {
			log.info("commentService.freeListByPage DB none Connect");
			log.info("commentService.freePageCount DB none Connect");
		}
		model.addAttribute("comments", comment);
		model.addAttribute("totalPage", totalPage);
		return "nonsession/freeboard/freeboard";
	}

	// 자유 -단일게시물 보기
	// [2026-09-12] "자유게시판에 비밀글 체크를 하도록 해서, 비밀글인 경우 로그인한 유저만
	// 보도록" 요청 -- 비밀글(SECRET_YN='Y')인데 세션에 로그인 정보(Users)가 없으면 내용/댓글은
	// 아예 담지 않고 secretLocked 플래그만 넘긴다(JSP가 원문 대신 잠금 안내를 보여줌).
	@RequestMapping(value = "/freeView", method = RequestMethod.GET)
	public String noticeView(Model model, @RequestParam int commentNo, HttpSession session,
			HttpServletRequest request, HttpServletResponse response) {
		List<CommentReply> reply = null;
		Comments comment = null;
		boolean secretLocked = false;
		try {
			comment = commentService.selectComment(commentNo);
			boolean isSecret = "Y".equals(comment.getSecretYn());
			boolean loggedIn = session.getAttribute("Users") != null;
			// [2026-10-07] 조회수: 쿠키로 24시간 중복 제외, 작성자/잠금 화면/봇 제외 (BoardViewCounter)
			BoardViewCounter.count(commentService, request, response, session, comment, isSecret && !loggedIn);
			if (isSecret && !loggedIn) {
				secretLocked = true;
				comment.setCommentContent("");
			} else {
				reply = commentService.selectReplyList(commentNo);
				comment.setCommentContent(HtmlSanitizer.clean(comment.getCommentContent().replaceAll("？", "")));
			}
		} catch (Exception e) {
			log.info("commentService.selectReplyList DB none Connect");
			log.info("commentService.selectComment DB none Connect");
		}

		model.addAttribute("comment", comment);
		model.addAttribute("replys", reply);
		model.addAttribute("secretLocked", secretLocked);
		return "nonsession/freeboard/freeboard_view";
	}

	// 공지 쓰기 페이지로 넘어감
	@RequestMapping(value = "/session/boardsign", method = RequestMethod.GET)
	public String noticeWrtie(Model model) {
		return "session/freeboard/freeboard_sign";
	}

	// 자유게시판 글 쓰기
	@RequestMapping(value = "/boardWrite", method = RequestMethod.POST)
	public String commentWrite(Model model, HttpServletRequest request, HttpSession session) {

		String commentName = request.getParameter("title");
		String commentContent = request.getParameter("content");
		String secretYn = "Y".equals(request.getParameter("secretYn")) ? "Y" : "N";
		Users u = (Users) session.getAttribute("Users");
		if (u == null) return "redirect:/loginCheck";
		String userId = u.getUserId();
		try {
			commentService.writeFreeComment(commentName, commentContent, userId, secretYn);
			my.prac.core.util.S55AdminPush.notify("📝 자유게시판 새 글", commentName + " (" + userId + ")"); // [2026-11-04] 관리자 폰 알림
		} catch (Exception e) {
			log.info("commentService.writeFreeComment DB none Connect");
		}

		return "redirect:/freeView?commentNo=" + commentService.currentNo();
	}

	// 공지사항 수정창으로 넘어가기
	@RequestMapping(value = "/session/freeUpdate", method = RequestMethod.POST)
	public String noticeUpdate(Model model, HttpServletRequest request, HttpSession session) {
		String commentNo = request.getParameter("commentNo");
		if (!BoardAuth.mayModify(commentService, session, commentNo)) return BoardAuth.denied(session, "/freeView?commentNo=" + commentNo);
		Comments comment = null;
		try {
			comment = commentService.selectComment(Integer.parseInt(commentNo));
			comment.setCommentContent(HtmlSanitizer.clean(comment.getCommentContent().replaceAll("？", "")));
		} catch (Exception e) {
			log.info("commentService.selectComment DB none Connect");
		}
		model.addAttribute("comment", comment);
		return "session/freeboard/freeboard_change";
	}

	// 공지 수정하기
	@RequestMapping(value = "/freeUpdate", method = RequestMethod.POST)
	public String commentUpdate(Model model, HttpServletRequest request, HttpSession session) {

		String commentNo = request.getParameter("commentNo");
		if (!BoardAuth.mayModify(commentService, session, commentNo)) return BoardAuth.denied(session, "/freeView?commentNo=" + commentNo);
		String commentName = request.getParameter("title");
		String commentContent = request.getParameter("content");
		String secretYn = "Y".equals(request.getParameter("secretYn")) ? "Y" : "N";

		try {
			commentService.updateComment(Integer.parseInt(commentNo), commentName, commentContent, secretYn);
		} catch (Exception e) {
			log.info("commentService.updateComment DB none Connect");
		}
		return "redirect:/freeView?commentNo=" + commentNo;
	}

	// 공지 삭제
	@RequestMapping(value = "/freeDelete", method = RequestMethod.POST)
	public String commentDelete(Model model, HttpServletRequest request, HttpSession session) {
		String commentNo = request.getParameter("commentNo");
		if (!BoardAuth.mayModify(commentService, session, commentNo)) return BoardAuth.denied(session, "/freeView?commentNo=" + commentNo);
		int result = 0;
		try {
			result = commentService.deleteComment(Integer.parseInt(commentNo));
			if (result == 1) {
				session.setAttribute("message", "정상 삭제 완료");
			}
		} catch (Exception e) {
			log.info("commentService.deleteComment DB none Connect");
		}
		return "redirect:/free?page=1";
	}

	// [2026-12-24] "공유 · 자유게시판에 로그인되어 있으면 완료 처리" -- 상세 화면 버튼(ajax). done=Y 완료 / N 취소. 로그인 안 했으면 LOGIN.
	@RequestMapping(value = "/freeDone", method = RequestMethod.POST)
	public @ResponseBody String freeDone(@RequestParam int commentNo, @RequestParam String done, HttpSession session) {
		Users su = (Users) session.getAttribute("Users");
		if (su == null) return "LOGIN";
		try {
			return commentService.updateCommentDone(commentNo, done, su.getUserId()) == 1 ? "OK" : "NONE";
		} catch (Exception e) {
			log.info("commentService.updateCommentDone DB none Connect");
			return "ERROR";
		}
	}

	// 댓글달기 ajax
	@RequestMapping(value = "/session/replyRegist", method = RequestMethod.POST)
	public @ResponseBody String ajaxreply(@RequestParam(required = false) String userId, @RequestParam String replyContent,
			@RequestParam int commentNo, HttpSession session) {
		// [2026-10-07] 작성자는 화면이 보낸 userId가 아니라 로그인 세션의 사용자만 쓴다(남의 명의로 댓글 작성 방지).
		Users su = (Users) session.getAttribute("Users");
		if (su == null) return "LOGIN";
		try {
			commentService.insertReply(replyContent, commentNo, su.getUserId());
		} catch (Exception e) {
			log.info("commentService.insertReply DB none Connect");
		}

		return "OK";
	}

	// 검색기능(자유게시판) ajax 카테고리와 검색키워드를 받아옴
	@RequestMapping(value = "/search", method = RequestMethod.POST)
	public @ResponseBody List<Comments> ajaxsearch(@RequestParam String category, @RequestParam String keyword,
			Model model, HttpSession session) {
		List<Comments> result = new ArrayList<>();
		try {
			if (category.equals("제목")) {
				result = commentService.freeSearchListByPage(keyword, 1);
				model.addAttribute("comments", result);
			} else if (category.equals("내용")) {
				result = commentService.freeSearchContentListByPage(keyword, 1);
			} else if (category.equals("닉네임")) {
				result = commentService.freeSearchNickListByPage(keyword, 1);
			}
		} catch (Exception e) {
			log.info("commentService.freeSearchListByPage DB none Connect");
		}
		return BoardAuth.hideSecrets(result, session, category); // [2026-10-07] 비로그인에게 비밀글 본문 숨김
	}

}
