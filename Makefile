.PHONY: check

# The one check command. It compiles the code and runs every test, including
# the layering test (ArchitectureTest). CI runs the same command.
check:
	./mvnw -B verify
