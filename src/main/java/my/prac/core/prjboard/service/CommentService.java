package my.prac.core.prjboard.service;

import java.util.List;

import my.prac.core.dto.CommentReply;
import my.prac.core.dto.Comments;

public interface CommentService {
	// 분류별 총 게시물 수(공지사항)
	public int noticePageCount();

	// 분류별 총 게시물 수(자유게시판)
	public int freePageCount();

	// [2026-09-16 신설] 분류별 총 게시물 수(비밀게시판)
	public int secretPageCount();

	// 카운트 올리기
	public int count(int commentNo);

	// 단일 게시글 보기
	public Comments selectComment(int commentNo);

	// 게시글 쓰기(공지사항)
	public int writeNoticeComment(String commentName, String commentContent, String userId);

	// 게시글 쓰기(자유게시판)
	public int writeFreeComment(String commentName, String commentContent, String userId);

	// 게시글 쓰기(자유게시판) - 비밀글 여부 포함
	public int writeFreeComment(String commentName, String commentContent, String userId, String secretYn);

	// [2026-09-16 신설] 게시글 쓰기(비밀게시판) -- 로그인 유저만 접근 가능한 별도 게시판이라
	// SECRET_YN은 항상 'Y'로 고정(개별 글 단위 토글은 필요 없음).
	public int writeSecretComment(String commentName, String commentContent, String userId);

	// 게시글 수정
	public int updateComment(int commentNo, String commentName, String commentContent);

	// 게시글 수정 - 비밀글 여부 포함
	public int updateComment(int commentNo, String commentName, String commentContent, String secretYn);

	/** [2026-12-24] 완료 표시(Y/N) -- 누가 했는지 함께 */
	public int updateCommentDone(int commentNo, String doneYn, String userId);

	// 게시글 삭제 --댓글까지 지워야함
	public int deleteComment(int commentNo);

	// [2026-09-16 신설] 자유게시판 글을 비밀게시판으로 이동(카테고리만 변경) -- thjeon 유저 전용.
	public int moveCommentToSecret(int commentNo);

	// 페이지당 리스트를 보여줌(공지사항)
	public List<Comments> noticeListByPage(int page);

	// 페이지당 리스트를 보여줌(자유게시판)
	public List<Comments> freeListByPage(int page);

	// [2026-09-16 신설] 페이지당 리스트를 보여줌(비밀게시판)
	public List<Comments> secretListByPage(int page);

	// 이름검색 리스트를 페이지별로 보여줌(공지사항)
	public List<Comments> noticeSearchListByPage(String commentName, int page);

	// 이름검색 리스트를 페이지별로 보여줌(자유게시판)
	public List<Comments> freeSearchListByPage(String commentName, int page);

	// [2026-09-16 신설] 이름검색 리스트를 페이지별로 보여줌(비밀게시판)
	public List<Comments> secretSearchListByPage(String commentName, int page);

	// 내용검색으로 리스트를 페이지별로 보여줌(공지사항)
	public List<Comments> noticeSearchContentListByPage(String commentContent, int page);

	// 내용검색으로 리스트를 페이지별로 보여줌(자유게시판)
	public List<Comments> freeSearchContentListByPage(String commentContent, int page);

	// [2026-09-16 신설] 내용검색으로 리스트를 페이지별로 보여줌(비밀게시판)
	public List<Comments> secretSearchContentListByPage(String commentContent, int page);

	// 닉네임검색으로 리스트를 페이지별로 보여줌(공지사항)
	public List<Comments> noticeSearchNickListByPage(String userNick, int page);

	// 닉네임검색으로 리스트를 페이지별로 보여줌(자유게시판)
	public List<Comments> freeSearchNickListByPage(String userNick, int page);

	// [2026-09-16 신설] 닉네임검색으로 리스트를 페이지별로 보여줌(비밀게시판)
	public List<Comments> secretSearchNickListByPage(String userNick, int page);

	// 가장 최신의 글번호를 가져옴
	public int currentNo();

	public List<Comments> selectNoticeTop5();

	public List<Comments> selectFreeTop5();

	// 특정 게시글번호로 되어있는 댓글목록 조회 list
	public List<CommentReply> selectReplyList(int replyCommentNo);

	// 댓글 달기 기능 map으로 데이터 받음.댓글내용,게시글번호,작성자
	public int insertReply(String replyContent, int replyCommentNo, String userId);

	// 댓글 삭제 기능 번호로
	public int deleteReply(int replyNo);
}
