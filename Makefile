VERSION=$(shell git describe --always --tags)
export VERSION
BUILD_TIME=$(shell date '+%Y-%m-%d %H:%M')
export BUILD_TIME
SRC_DIR=src/com/shmuelzon/HomeAssistantFloorPlan
SRCS=$(wildcard $(SRC_DIR)/*)
OBJS=$(subst src/,build/,$(SRCS:.java=.class))

SWEET_HOME_VERSION=7.5

SWEET_HOME_JAR=dl/SweetHome3D-$(SWEET_HOME_VERSION).jar
J3D_CORE_JAR=dl/j3dcore.jar
J3D_VECMATH_JAR=dl/vecmath.jar
JAVA_DEPENDENCIES=$(SWEET_HOME_JAR) $(J3D_CORE_JAR) $(J3D_VECMATH_JAR)
PLUGIN=HomeAssistantFloorPlanPlugin-$(VERSION).sh3p

DOCKER_CMD :=
ifeq ($(wildcard /.dockerenv),)
ifneq ($(shell which docker),)
  # Use the current Docker context if its daemon answers; otherwise fall back to the
  # "default" context (e.g. Docker Desktop selected but not running / broken).
  DOCKER_BIN := $(shell docker info >/dev/null 2>&1 && echo docker || (docker --context default info >/dev/null 2>&1 && echo "docker --context default"))
  ifneq ($(DOCKER_BIN),)
    DOCKER_CMD := $(DOCKER_BIN) run $(if $(TERM),-it )--rm --user $(shell id -u):$(shell id -g) --volume $(PWD):$(PWD) --workdir $(PWD) eclipse-temurin:8-noble
  endif
endif
endif

ifneq ($(V),)
  Q :=
define exec
	$3
endef
else
  Q := @
define exec
	@echo "$1\\t$2"
	@output=`$3 2>&1` || (echo "$$output"; false)
endef
endif

define download
	$(Q)mkdir -p dl/
	$(call exec,DL,$2,wget -4 --quiet --show-progress -O $1 $2)
endef

$(SWEET_HOME_JAR):
	$(call download,$@,https://sourceforge.net/projects/sweethome3d/files/SweetHome3D/SweetHome3D-$(SWEET_HOME_VERSION)/SweetHome3D-$(SWEET_HOME_VERSION).jar)

$(J3D_CORE_JAR):
	$(call download,$@,https://jogamp.org/deployment/java3d/1.6.0-final/j3dcore.jar)

$(J3D_VECMATH_JAR):
	$(call download,$@,https://jogamp.org/deployment/java3d/1.6.0-final/vecmath.jar)

build/%.class: src/%.java $(JAVA_DEPENDENCIES)
	$(call exec,JAVA,$@,$(DOCKER_CMD) javac -classpath "dl/*:src" -target 1.8 -source 1.8 -Xlint:-options -d build $<)

.PHONY: FORCE
FORCE:

# FORCE as an extra prerequisite makes this rule always re-run: VERSION/BUILD_TIME come
# from `git describe`/`date`, not from a file, so make has no other way to notice they
# changed between runs and would otherwise keep stale version/buildTime values from a
# previous build in build/ (and thus silently in the next .sh3p) across a plain `make test`.
build/%.properties: src/%.properties FORCE
	$(Q)mkdir -p $(dir $@)
	$(call exec,GEN,$@,envsubst < $< > $@)

$(PLUGIN): $(OBJS)
	$(call exec,JAR,$@,$(DOCKER_CMD) jar -cf $@ -C build .)

build: $(PLUGIN)

clean:
	$(Q)rm -rf build build-test *.sh3p

distclean: clean
	$(Q)rm -rf dl

install: $(PLUGIN)
	$(Q)rm -f ~/.eteks/sweethome3d/plugins/HomeAssistantFloorPlanPlugin-*.sh3p
	$(call exec,INSTALL,$(PLUGIN),install -D $(PLUGIN) -t ~/.eteks/sweethome3d/plugins/)

uninstall:
	$(call exec,UNINSTALL,$(PLUGIN),rm -f ~/.eteks/sweethome3d/plugins/$(PLUGIN))

# Sweet Home 3D 7.5 itself crashes on start with Java 27 (NPE in SwingTools.updateComponentDefaults,
# before any plugin is loaded); tested fine with Java 21. Pick the first Java with major version
# <= TEST_JAVA_MAX instead of whatever `java` is first in PATH (VS Code puts its "latest" JDK there).
# Override with `make test TEST_JAVA=/path/to/java`.
TEST_JAVA_MAX ?= 21
TEST_JAVA_CANDIDATES = java $(wildcard /usr/lib/jvm/java-21-openjdk*/bin/java /usr/lib/jvm/java-17-openjdk*/bin/java /usr/lib/jvm/java-11-openjdk*/bin/java /usr/lib/jvm/java-8-openjdk*/bin/java /usr/lib/jvm/temurin-*/bin/java)
TEST_JAVA ?= $(shell for j in $(TEST_JAVA_CANDIDATES); do \
	v=$$($$j -version 2>&1 | sed -n '1s/.*version "\([0-9]*\)\.\{0,1\}\([0-9]*\).*/\1 \2/p'); \
	set -- $$v; m=$$1; [ "$$m" = 1 ] && m=$$2; \
	[ -n "$$m" ] && [ "$$m" -le $(TEST_JAVA_MAX) ] && { command -v $$j; break; }; done)

test: install
	$(Q)if [ -z "$(TEST_JAVA)" ]; then echo "No Java <= $(TEST_JAVA_MAX) found (Sweet Home 3D $(SWEET_HOME_VERSION) crashes on newer ones). Install e.g. openjdk-21-jre or pass TEST_JAVA=/path/to/java"; exit 1; fi
	@echo "RUN	$(TEST_JAVA) -jar $(SWEET_HOME_JAR)"
	$(Q)$(TEST_JAVA) -jar $(SWEET_HOME_JAR)

# Headless smoke test (no GUI, no rendering). Test classes go to build-test/, never into
# build/ or the .sh3p. Without SH3D an in-memory fixture is used; with SH3D=<file> that file
# is first copied to build-test/input.sh3d (inside the Docker volume) and only the copy is read.
TEST_SRCS=$(wildcard test/com/shmuelzon/HomeAssistantFloorPlan/*.java)
SH3D ?=
CHECK_JAVA_OPTS ?= -Xmx2g

check: $(OBJS) $(TEST_SRCS)
	$(Q)rm -rf build-test && mkdir -p build-test
	$(call exec,JAVAC,build-test,$(DOCKER_CMD) javac -classpath "dl/*:build" -target 1.8 -source 1.8 -Xlint:-options -d build-test $(TEST_SRCS))
ifneq ($(SH3D),)
	$(Q)cp "$(SH3D)" build-test/input.sh3d
	$(Q)$(DOCKER_CMD) java -Djava.awt.headless=true $(CHECK_JAVA_OPTS) -classpath "dl/*:build:build-test" com.shmuelzon.HomeAssistantFloorPlan.SmokeTest build-test/input.sh3d
else
	$(Q)$(DOCKER_CMD) java -Djava.awt.headless=true $(CHECK_JAVA_OPTS) -classpath "dl/*:build:build-test" com.shmuelzon.HomeAssistantFloorPlan.SmokeTest
endif

.PHONY: check

.DEFAULT_GOAL:=build
.PHONY: build clean distclean install uninstall test
