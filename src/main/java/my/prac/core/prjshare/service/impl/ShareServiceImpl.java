package my.prac.core.prjshare.service.impl;

import java.util.HashMap;
import java.util.List;

import javax.annotation.Resource;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import my.prac.core.dto.Shareboard;
import my.prac.core.prjshare.dao.ShareDAO;
import my.prac.core.prjshare.service.ShareService;

@Service("core.prjshare.ShareService")
public class ShareServiceImpl implements ShareService {
	@Resource(name = "core.prjshare.ShareDAO")
	ShareDAO shareDAO;

	@Override
	public List<Shareboard> selectShareListByPage(int page) {
		return shareDAO.selectShareListByPage(page);
	}

	@Override
	public int selectSharePageCount() {
		return shareDAO.selectSharePageCount();
	}

	@Override
	public Shareboard selectShareHist(HashMap<String, Object> shareMap) {
		return shareDAO.selectShareHist(shareMap);
	}

	@Override
	public Shareboard selectShare(int shareNo) {
		return shareDAO.selectShare(shareNo);
	}

	@Override
	public int insertShareTx(Shareboard share) {
		int rtn = shareDAO.insertShare(share);
		if (rtn < 1) {
			System.out.println("insertShare rtn 0");
		}
		int newRtn = shareDAO.selectMaxShareNo(share);
		return newRtn;
	}

	@Override
	public int updateShareDone(int shareNo, String doneYn, String userId) { // [2026-12-24]
		java.util.HashMap<String, Object> map = new java.util.HashMap<>();
		map.put("shareNo", shareNo);
		map.put("doneYn", "Y".equals(doneYn) ? "Y" : "N");
		map.put("doneId", userId);
		return shareDAO.updateShareDone(map);
	}

	@Override
	public int updateShareTx(Shareboard share) {
		int rtn = 0;
		rtn = shareDAO.insertShareHist(shareDAO.selectShare(share.getShareNo()));
		if (rtn < 1) {
			System.out.println("insertShareHist rtn 0");
		}

		rtn = shareDAO.updateShare(share);
		if (rtn < 1) {
			System.out.println("updateShare rtn 0");
		}

		return rtn;
	}
	
	@Override
	public int selectVersionCheck(HashMap<String, Object> paramMap) {
		return shareDAO.selectVersionCheck(paramMap);
	}
	
	@Override
	public List<Integer> selectShareHistList(int shareNo) {
		return shareDAO.selectShareHistList(shareNo);
	}

	// [2026-09-16 신설] 공유게시판 -> 비밀게시판 이동용 삭제(원본 제거, 이력부터 지움).
	@Override
	@Transactional
	public int deleteShareTx(int shareNo) {
		shareDAO.deleteShareHist(shareNo);
		return shareDAO.deleteShare(shareNo);
	}

}
