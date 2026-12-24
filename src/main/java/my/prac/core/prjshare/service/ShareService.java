package my.prac.core.prjshare.service;

import java.util.HashMap;
import java.util.List;

import my.prac.core.dto.Shareboard;

public interface ShareService {

	// 페이지당 리스트를 보여줌(공유게시판)
	public List<Shareboard> selectShareListByPage(int page);

	// 분류별 총 게시물 수(공유게시판)
	public int selectSharePageCount();

	// 단일 게시글 보기
	public Shareboard selectShare(int shareNo);

	// 히스토리 보기
	public Shareboard selectShareHist(HashMap<String, Object> shareMap);

	// 게시글 쓰기(공유게시판)
	public int insertShareTx(Shareboard share);

	// 게시글 수정
	public int updateShareTx(Shareboard share);

	/** [2026-12-24] 완료 표시(Y/N) -- 누가 했는지 함께 */
	public int updateShareDone(int shareNo, String doneYn, String userId);
	// 게시글수정시 버전체크
	public int selectVersionCheck(HashMap<String, Object> paramMap);

	public List<Integer> selectShareHistList(int shareNo);

	// [2026-09-16 신설] 공유게시판 글 삭제(이력 포함) -- 비밀게시판 이동용으로 신설.
	public int deleteShareTx(int shareNo);
}
