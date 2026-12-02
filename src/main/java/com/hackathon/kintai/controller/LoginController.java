package com.hackathon.kintai.controller;

import com.hackathon.kintai.model.User;
import com.hackathon.kintai.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
public class LoginController {

    @Autowired
    private UserRepository userRepo;

    @GetMapping("/")
    public String loginPage(HttpSession session, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        User sessionUser = (User) session.getAttribute("user");
        if (sessionUser != null && sessionUser.getUserId() != null) {
            User dbUser = userRepo.findById(sessionUser.getUserId()).orElse(null);
            if (dbUser != null && !Boolean.FALSE.equals(dbUser.getIsActive())) {
                return "redirect:/partner";
            }
        }
        return "login";
    }

    @PostMapping("/login")
    public String login(@RequestParam String loginInfo, @RequestParam String password, HttpSession session) {
        User user = userRepo.findByUserId(loginInfo)
                .orElseGet(() -> userRepo.findByName(loginInfo).orElse(null));

        if (user == null || Boolean.FALSE.equals(user.getIsActive())
                || user.getPasswordHash() == null || !user.getPasswordHash().equals(password)) {
            return "redirect:/?error=invalid_password";
        }

        session.setAttribute("user", user);
        return "redirect:/partner";
    }

    @RequestMapping(value = "/logout", method = {RequestMethod.GET, RequestMethod.POST})
    public String logout(HttpSession session, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setDateHeader("Expires", 0);

        session.invalidate();
        return "redirect:/?logout";
    }

    @GetMapping("/debug/reset-login")
    @ResponseBody
    public String resetLogin(HttpSession session) {
        session.invalidate();
        return "現在のセッションをリセットしました。";
    }

    @GetMapping("/change-lang")
    public String changeLanguage(@RequestParam("locale") String locale,
                                 @RequestParam(value = "redirect", defaultValue = "/") String redirect) {
        return "redirect:" + redirect;
    }
}