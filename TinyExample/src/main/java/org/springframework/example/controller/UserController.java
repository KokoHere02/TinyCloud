package org.springframework.example.controller;

import java.io.FileNotFoundException;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.example.entity.User;
import org.springframework.example.service.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.web.annotations.PathVariable;
import org.springframework.web.annotations.RequestBody;
import org.springframework.web.annotations.RequestMapping;
import org.springframework.web.annotations.ResponseBody;
import org.springframework.web.enums.RequestMethod;

/**
 * @author hch
 * @date 2026/10/7
 */
@Controller
@RequestMapping("/api")
public class UserController {

	@Autowired
	private UserService userService;

	@ResponseBody
	@RequestMapping(value = "/user/list",method = RequestMethod.GET)
	public List<User> list() {
		return userService.findAll();
	}

	@ResponseBody
	@RequestMapping(value = "/user",method = RequestMethod.POST)
	public int insert(@RequestBody User user)  {
		return userService.insert(user);
	}

	@ResponseBody
	@RequestMapping(value = "/user",method = RequestMethod.PUT)
	public int update(@RequestBody User user) {
		return userService.updateById(user);
	}

	@ResponseBody
	@RequestMapping(value = "/user/{id}",method = RequestMethod.DELETE)
	public void deleteById(@PathVariable("id") int id) {
		userService.deleteById(id);
	}

}